package main

import (
	"io/fs"
	"net/url"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"unicode"
)

var mediaExtensions = map[string]bool{
	".mp4": true, ".mkv": true, ".webm": true, ".avi": true, ".mov": true,
	".flv": true, ".wmv": true, ".m4v": true, ".mpg": true, ".mpeg": true, ".3gp": true, ".ts": true,
	".mp3": true, ".flac": true, ".m4a": true, ".wav": true, ".ogg": true, ".opus": true, ".aac": true, ".wma": true,
}

func isMediaFile(name string) bool {
	ext := strings.ToLower(filepath.Ext(name))
	return mediaExtensions[ext]
}

func normalizeTitle(s string) string {
	s = strings.ToLower(strings.TrimSpace(s))
	ext := strings.ToLower(filepath.Ext(s))
	if mediaExtensions[ext] {
		s = strings.TrimSuffix(s, ext)
	}
	var b strings.Builder
	for _, r := range s {
		if unicode.IsLetter(r) || unicode.IsNumber(r) {
			b.WriteRune(r)
		}
	}
	return b.String()
}

// uriToLocalPath decodes a VLC file:// URI without turning '+' into space.
func uriToLocalPath(rawURI string) string {
	trimmed := strings.TrimSpace(rawURI)
	if trimmed == "" {
		return ""
	}
	if strings.HasPrefix(strings.ToLower(trimmed), "file:///") {
		rest := trimmed[len("file:///"):]
		decoded, err := url.PathUnescape(rest)
		if err != nil {
			decoded = rest
		}
		// On Linux/Android paths start with '/', whereas Windows starts with "C:/"
		if len(decoded) >= 2 && decoded[1] == ':' {
			return filepath.FromSlash(decoded)
		}
		return "/" + decoded
	}
	if strings.HasPrefix(strings.ToLower(trimmed), "file://") {
		rest := trimmed[len("file://"):]
		decoded, err := url.PathUnescape(rest)
		if err != nil {
			decoded = rest
		}
		return filepath.FromSlash(decoded)
	}
	decoded, err := url.PathUnescape(trimmed)
	if err == nil {
		return decoded
	}
	return trimmed
}

// localPathToFileURI builds an RFC 3986 file:/// URI keeping '+' intact and escaping spaces/#/?/%
func localPathToFileURI(absPath string) string {
	slashed := filepath.ToSlash(absPath)
	parts := strings.Split(slashed, "/")
	for i, p := range parts {
		if i == 0 && strings.HasSuffix(p, ":") {
			// Windows drive letter e.g. "C:"
			continue
		}
		escaped := url.PathEscape(p)
		// Keep '+' literal in file:// URI so vlc_uri2path sees '+' directly
		escaped = strings.ReplaceAll(escaped, "%2B", "+")
		parts[i] = escaped
	}
	joined := strings.Join(parts, "/")
	if strings.HasPrefix(joined, "/") {
		return "file://" + joined
	}
	return "file:///" + joined
}

// extractMediaItemFromURI extracts the relative path inside A+Musicas from a VLC URI or file path.
func extractMediaItemFromURI(rawURI string, fallbackTitle string, musicRoot string) MediaItem {
	localPath := uriToLocalPath(rawURI)
	slashedPath := strings.Trim(filepath.ToSlash(localPath), " ")
	slashedRoot := strings.TrimRight(filepath.ToSlash(musicRoot), "/")

	var relPath string
	lowerPath := strings.ToLower(slashedPath)
	lowerRoot := strings.ToLower(slashedRoot)

	if slashedRoot != "" && strings.HasPrefix(lowerPath, lowerRoot+"/") {
		relPath = slashedPath[len(slashedRoot)+1:]
	} else {
		// Look for any known A+Musicas / A + Músicas variant anywhere in the path
		for _, variant := range folderMarkerVariants {
			lowerVariant := strings.ToLower(variant)
			marker := "/" + lowerVariant + "/"
			if idx := strings.Index(lowerPath, marker); idx >= 0 {
				relPath = slashedPath[idx+len(marker):]
				break
			} else if strings.HasPrefix(lowerPath, lowerVariant+"/") {
				relPath = slashedPath[len(lowerVariant)+1:]
				break
			}
		}
	}

	fileName := ""
	if slashedPath != "" {
		base := slashedPath
		if idx := strings.LastIndex(slashedPath, "/"); idx >= 0 {
			base = slashedPath[idx+1:]
		}
		fileName = base
	}
	if relPath == "" && fileName != "" {
		relPath = fileName
	}

	title := strings.TrimSpace(fallbackTitle)
	if title == "" && fileName != "" {
		ext := filepath.Ext(fileName)
		title = strings.TrimSuffix(fileName, ext)
	}

	return MediaItem{
		RelPath:  relPath,
		FileName: fileName,
		Title:    title,
	}
}

type musicIndex struct {
	byRelLower  map[string]string
	byFileLower map[string]string
	byStemNorm  map[string]string
}

func buildMusicIndex(musicRoot string) *musicIndex {
	idx := &musicIndex{
		byRelLower:  make(map[string]string),
		byFileLower: make(map[string]string),
		byStemNorm:  make(map[string]string),
	}
	info, err := os.Stat(musicRoot)
	if err != nil || !info.IsDir() {
		return idx
	}
	_ = filepath.WalkDir(musicRoot, func(path string, d fs.DirEntry, err error) error {
		if err != nil || d.IsDir() {
			return nil
		}
		name := d.Name()
		if strings.HasPrefix(name, ".") || !isMediaFile(name) {
			return nil
		}
		rel, relErr := filepath.Rel(musicRoot, path)
		if relErr == nil {
			relSlash := filepath.ToSlash(rel)
			idx.byRelLower[strings.ToLower(relSlash)] = path
		}
		lowerName := strings.ToLower(name)
		if _, exists := idx.byFileLower[lowerName]; !exists {
			idx.byFileLower[lowerName] = path
		}
		norm := normalizeTitle(name)
		if norm != "" {
			if _, exists := idx.byStemNorm[norm]; !exists {
				idx.byStemNorm[norm] = path
			}
		}
		return nil
	})
	return idx
}

// resolveItemsToLocalFiles resolves incoming items to existing local file paths inside musicRoot.
// It also adjusts currentIndex if any preceding items could not be matched.
func resolveItemsToLocalFiles(musicRoot string, items []MediaItem, currentIndex int) (resolvedPaths []string, adjustedIndex int) {
	if len(items) == 0 {
		return nil, 0
	}
	var idx *musicIndex
	getIndex := func() *musicIndex {
		if idx == nil {
			idx = buildMusicIndex(musicRoot)
		}
		return idx
	}

	adjustedIndex = 0
	for i, item := range items {
		var matched string

		// Tier 1: Exact relative path check on disk
		if item.RelPath != "" {
			relClean := filepath.FromSlash(strings.TrimLeft(item.RelPath, "/\\"))
			candidate := filepath.Join(musicRoot, relClean)
			// Prevent path traversal outside musicRoot
			if isWithinRoot(musicRoot, candidate) {
				if st, err := os.Stat(candidate); err == nil && !st.IsDir() {
					matched = candidate
				}
			}
		}

		// Tier 2: Case-insensitive relative path
		if matched == "" && item.RelPath != "" {
			relSlash := strings.ToLower(strings.TrimLeft(strings.ReplaceAll(item.RelPath, "\\", "/"), "/"))
			if p, ok := getIndex().byRelLower[relSlash]; ok {
				matched = p
			}
		}

		// Tier 3: Filename match anywhere inside A+Musicas
		if matched == "" && item.FileName != "" {
			if p, ok := getIndex().byFileLower[strings.ToLower(item.FileName)]; ok {
				matched = p
			}
		}

		// Tier 4: Normalized title / stem match anywhere inside A+Musicas
		if matched == "" {
			for _, candidateTitle := range []string{item.FileName, item.Title, item.RelPath} {
				norm := normalizeTitle(filepath.Base(candidateTitle))
				if norm != "" {
					if p, ok := getIndex().byStemNorm[norm]; ok {
						matched = p
						break
					}
				}
			}
		}

		if matched != "" {
			if i == currentIndex {
				adjustedIndex = len(resolvedPaths)
			} else if i < currentIndex && adjustedIndex < len(resolvedPaths) {
				adjustedIndex = len(resolvedPaths)
			}
			resolvedPaths = append(resolvedPaths, matched)
		}
	}

	if adjustedIndex >= len(resolvedPaths) {
		adjustedIndex = 0
	}
	return resolvedPaths, adjustedIndex
}

func isWithinRoot(root, target string) bool {
	absRoot, err1 := filepath.Abs(root)
	absTarget, err2 := filepath.Abs(target)
	if err1 != nil || err2 != nil {
		return false
	}
	if runtime.GOOS == "windows" {
		absRoot = strings.ToLower(absRoot)
		absTarget = strings.ToLower(absTarget)
	}
	rel, err := filepath.Rel(absRoot, absTarget)
	if err != nil {
		return false
	}
	return rel != ".." && !strings.HasPrefix(rel, ".."+string(filepath.Separator))
}
