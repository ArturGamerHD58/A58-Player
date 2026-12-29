//go:build !windows

package main

func openDashboardWindow(dashURL string) {
	openBrowser(dashURL)
}
