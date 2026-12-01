//go:build windows

package main

import (
	"os"
	"path/filepath"

	"golang.org/x/sys/windows"
)

// recordingsDir is "True Oldies Channel" inside the user's Music folder.
func recordingsDir() string {
	music, err := windows.KnownFolderPath(windows.FOLDERID_Music, 0)
	if err != nil || music == "" {
		music = filepath.Join(os.Getenv("USERPROFILE"), "Music")
	}
	return filepath.Join(music, "True Oldies Channel")
}
