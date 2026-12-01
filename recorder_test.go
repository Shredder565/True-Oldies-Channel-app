package main

import (
	"bytes"
	"os"
	"testing"
	"time"
)

func seq(from, n int) []byte {
	b := make([]byte, n)
	for i := range b {
		b[i] = byte((from + i) % 251)
	}
	return b
}

// 10 MP3 bytes per 100 PCM bytes, so 300 unplayed PCM bytes = 30 MP3 bytes.
func feed(r *recorder, from, n int) {
	r.tap(seq(from, n))
	r.decoded(n * 10)
}

func TestRecordingHoldsWhatWasHeard(t *testing.T) {
	r := &recorder{}
	r.connected()
	feed(r, 0, 1000)
	path, err := r.start(t.TempDir(), time.Date(2026, 12, 1, 10, 15, 30, 0, time.UTC), 300)
	if err != nil {
		t.Fatal(err)
	}
	if !r.active() {
		t.Fatal("not active after start")
	}
	feed(r, 1000, 500)
	got, err := r.stop(300)
	if err != nil || got != path {
		t.Fatalf("stop = %q, %v", got, err)
	}
	data, _ := os.ReadFile(path)
	// Heard at start: byte 970. Heard at stop: byte 1470.
	if want := seq(970, 500); !bytes.Equal(data, want) {
		t.Fatalf("file has %d bytes starting %v, want 500 starting %v", len(data), data[:4], want[:4])
	}
	if again, _ := r.stop(0); again != "" {
		t.Fatal("second stop should report nothing")
	}
}

func TestRecentIsBounded(t *testing.T) {
	r := &recorder{}
	for i := 0; i < 100; i++ {
		r.tap(make([]byte, 64*1024))
	}
	if len(r.recent) > 2*recentSize || len(r.recent) < recentSize {
		t.Fatalf("recent holds %d bytes", len(r.recent))
	}
}

func TestStartBeforeAnyAudio(t *testing.T) {
	r := &recorder{}
	path, err := r.start(t.TempDir(), time.Now(), 5000)
	if err != nil {
		t.Fatal(err)
	}
	r.stop(5000)
	if st, _ := os.Stat(path); st.Size() != 0 {
		t.Fatalf("size %d", st.Size())
	}
}
