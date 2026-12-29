//go:build !windows

package main

func (s *AppState) startTray(dashURL string) {}

func cleanupTray() {}
