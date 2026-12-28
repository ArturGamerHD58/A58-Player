package main

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestExtractMediaItemPreservesPlus(t *testing.T) {
	cases := []struct {
		uri      string
		wantRel  string
		wantFile string
	}{
		{
			uri:      "file:///C:/Users/User/A+Musicas/Clips/Musica%201.mp4",
			wantRel:  "Clips/Musica 1.mp4",
			wantFile: "Musica 1.mp4",
		},
		{
			uri:      "file:///C:/Users/User/A%2BMusicas/Clips/Musica%201.mp4",
			wantRel:  "Clips/Musica 1.mp4",
			wantFile: "Musica 1.mp4",
		},
		{
			uri:      "file:///storage/emulated/0/A+Musicas/Rock/Linkin%20Park%20-%20Numb.mkv",
			wantRel:  "Rock/Linkin Park - Numb.mkv",
			wantFile: "Linkin Park - Numb.mkv",
		},
		{
			uri:      "file:///E:/A%20+%20M%C3%BAsicas/Clips/Musica%201.mp4",
			wantRel:  "Clips/Musica 1.mp4",
			wantFile: "Musica 1.mp4",
		},
	}

	for _, tc := range cases {
		got := extractMediaItemFromURI(tc.uri, "", "")
		if got.RelPath != tc.wantRel {
			t.Errorf("uri=%q: got RelPath=%q, want %q", tc.uri, got.RelPath, tc.wantRel)
		}
		if got.FileName != tc.wantFile {
			t.Errorf("uri=%q: got FileName=%q, want %q", tc.uri, got.FileName, tc.wantFile)
		}
	}
}

func TestResolveItemsFourTiersAndIndexAdjustment(t *testing.T) {
	root := t.TempDir()
	musicRoot := filepath.Join(root, "A+Musicas")
	if err := os.MkdirAll(filepath.Join(musicRoot, "Rock"), 0755); err != nil {
		t.Fatal(err)
	}
	if err := os.MkdirAll(filepath.Join(musicRoot, "Pop"), 0755); err != nil {
		t.Fatal(err)
	}

	f1 := filepath.Join(musicRoot, "Rock", "Numb.mp4")
	f2 := filepath.Join(musicRoot, "Pop", "Thriller (Official).mkv")
	f3 := filepath.Join(musicRoot, "Pop", "Billie Jean.mp4")
	for _, f := range []string{f1, f2, f3} {
		if err := os.WriteFile(f, []byte("fake"), 0644); err != nil {
			t.Fatal(err)
		}
	}

	items := []MediaItem{
		{RelPath: "Missing/NotFound.mp4", FileName: "NotFound.mp4", Title: "NotFound"}, // skipped -> shifts index
		{RelPath: "Rock/Numb.mp4", FileName: "Numb.mp4", Title: "Numb"},               // Tier 1 exact
		{RelPath: "pop/thriller (official).mkv", FileName: "thriller (official).mkv"}, // Tier 2 case-insensitive
		{RelPath: "OutraPasta/Billie Jean.mp4", FileName: "Billie Jean.mp4"},          // Tier 3 filename
		{RelPath: "", FileName: "", Title: "Billie Jean"},                             // Tier 4 normalized title
	}

	resolved, adjIdx := resolveItemsToLocalFiles(musicRoot, items, 2)
	if len(resolved) != 4 {
		t.Fatalf("expected 4 resolved files, got %d: %v", len(resolved), resolved)
	}
	if adjIdx != 1 {
		t.Fatalf("expected adjustedIndex=1 (shifted from 2 due to 1 missing), got %d", adjIdx)
	}
	if !strings.EqualFold(resolved[0], f1) || !strings.EqualFold(resolved[1], f2) || !strings.EqualFold(resolved[2], f3) || !strings.EqualFold(resolved[3], f3) {
		t.Errorf("unexpected resolved order: %v", resolved)
	}
}
