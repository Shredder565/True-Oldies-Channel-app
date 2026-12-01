package main

import (
	"fmt"
	"io"
	"os"
	"path/filepath"
	"sync"
	"time"
)

// ---------------------------------------------------------------------------
// Recording: the station's MP3 bytes are copied to a file exactly as they
// arrive, so a recording is the broadcast itself with no re-encoding.
//
// The stream runs several seconds ahead of the speaker because the player
// buffers audio. The recorder therefore keeps the most recent stream bytes
// and, when recording starts, begins the file with the part that has been
// downloaded but not yet heard; when recording stops it trims the same amount
// off the end. The file then holds what was heard between the two presses.
// ---------------------------------------------------------------------------

const recentSize = 512 * 1024 // > the player's ~12 s buffer, even at 320 kbit/s

type recorder struct {
	mu      sync.Mutex
	recent  []byte // tail of the stream on the current connection
	in, out int64  // MP3 bytes in / PCM bytes out on the current connection
	file    *os.File
	path    string
	written int64
	err     error // first failed write, e.g. disk full
}

// connected is called when a new connection starts: bytes from the previous
// one do not join up with it.
func (r *recorder) connected() {
	r.mu.Lock()
	r.recent, r.in, r.out = r.recent[:0], 0, 0
	r.mu.Unlock()
}

// tap sees every MP3 byte on its way into the decoder.
func (r *recorder) tap(p []byte) {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.in += int64(len(p))
	r.recent = append(r.recent, p...)
	if len(r.recent) > 2*recentSize {
		r.recent = append(r.recent[:0], r.recent[len(r.recent)-recentSize:]...)
	}
	if r.file != nil {
		n, err := r.file.Write(p)
		r.written += int64(n)
		if err != nil && r.err == nil {
			r.err = err // reported when the recording is stopped
		}
	}
}

// decoded counts the PCM bytes that came out of the decoder.
func (r *recorder) decoded(n int) {
	r.mu.Lock()
	r.out += int64(n)
	r.mu.Unlock()
}

// ahead converts PCM bytes not yet heard into the matching number of MP3 bytes.
func (r *recorder) ahead(unplayedPCM int) int64 {
	if r.out == 0 || unplayedPCM <= 0 {
		return 0
	}
	return int64(float64(unplayedPCM) * float64(r.in) / float64(r.out))
}

func (r *recorder) active() bool {
	r.mu.Lock()
	defer r.mu.Unlock()
	return r.file != nil
}

// start creates dir/True Oldies <date time>.mp3 and begins it with the audio
// that is still waiting to be played.
func (r *recorder) start(dir string, now time.Time, unplayedPCM int) (string, error) {
	r.mu.Lock()
	defer r.mu.Unlock()
	if r.file != nil {
		return r.path, nil
	}
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return "", err
	}
	path := filepath.Join(dir, fmt.Sprintf("True Oldies %s.mp3", now.Format("2006-01-02 15.04.05")))
	f, err := os.OpenFile(path, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0o644)
	if err != nil {
		return "", err
	}
	pre := r.ahead(unplayedPCM)
	if pre > int64(len(r.recent)) {
		pre = int64(len(r.recent))
	}
	n, err := f.Write(r.recent[int64(len(r.recent))-pre:])
	if err != nil {
		f.Close()
		os.Remove(path)
		return "", err
	}
	r.file, r.path, r.written, r.err = f, path, int64(n), nil
	return path, nil
}

// stop finishes the file, leaving out the audio that has not been played yet.
// It returns "" if nothing was being recorded.
func (r *recorder) stop(unplayedPCM int) (string, error) {
	r.mu.Lock()
	defer r.mu.Unlock()
	if r.file == nil {
		return "", nil
	}
	f, path := r.file, r.path
	r.file, r.path = nil, ""
	err := r.err
	if cut := r.ahead(unplayedPCM); cut > 0 && cut < r.written && err == nil {
		err = f.Truncate(r.written - cut)
	}
	if cerr := f.Close(); err == nil {
		err = cerr
	}
	return path, err
}

// tapReader calls fn with everything read through it.
type tapReader struct {
	r  io.Reader
	fn func([]byte)
}

func (t tapReader) Read(p []byte) (int, error) {
	n, err := t.r.Read(p)
	if n > 0 {
		t.fn(p[:n])
	}
	return n, err
}
