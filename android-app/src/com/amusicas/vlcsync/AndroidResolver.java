package com.amusicas.vlcsync;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AndroidResolver {
    private static final Set<String> VIDEO_EXTS = new HashSet<>(Arrays.asList(
            ".mp4", ".mkv", ".webm", ".avi", ".mov", ".flv", ".wmv", ".m4v", ".mpg", ".mpeg", ".3gp", ".ts"
    ));
    private static final Set<String> AUDIO_EXTS = new HashSet<>(Arrays.asList(
            ".mp3", ".flac", ".m4a", ".wav", ".ogg", ".opus", ".aac", ".wma"
    ));

    private AndroidResolver() {}

    public static boolean isVideoFile(String name) {
        String ext = getExtLower(name);
        return VIDEO_EXTS.contains(ext);
    }

    public static boolean isMediaFile(String name) {
        String ext = getExtLower(name);
        return VIDEO_EXTS.contains(ext) || AUDIO_EXTS.contains(ext);
    }

    private static String getExtLower(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot < 0) return "";
        return name.substring(dot).toLowerCase(Locale.ROOT);
    }

    public static String normalizeTitle(String s) {
        if (s == null) return "";
        String lower = s.trim().toLowerCase(Locale.ROOT);
        String ext = getExtLower(lower);
        if (VIDEO_EXTS.contains(ext) || AUDIO_EXTS.contains(ext)) {
            lower = lower.substring(0, lower.length() - ext.length());
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    // Uri.decode preserves literal '+' (crucial for A+Musicas!)
    public static String uriToLocalPath(String rawUri) {
        if (rawUri == null || rawUri.trim().isEmpty()) return "";
        String t = rawUri.trim();
        if (t.toLowerCase(Locale.ROOT).startsWith("file://")) {
            String rest = t.substring(7);
            return Uri.decode(rest);
        }
        return Uri.decode(t);
    }

    public static String fileToVlcUri(File file) {
        String abs = file.getAbsolutePath();
        String[] parts = abs.split("/");
        StringBuilder sb = new StringBuilder("file://");
        for (String p : parts) {
            if (p.isEmpty()) continue;
            sb.append('/');
            // Uri.encode encodes spaces/#/?/% while allowing '+' literal via allow parameter
            sb.append(Uri.encode(p, "+-_.!~*'()"));
        }
        return sb.toString();
    }

    public static JSONObject extractMediaItem(String rawUri, String fallbackTitle, String musicRoot) {
        String localPath = uriToLocalPath(rawUri).replace('\\', '/').trim();
        String normRoot = musicRoot == null ? "" : musicRoot.replace('\\', '/');
        while (normRoot.endsWith("/")) {
            normRoot = normRoot.substring(0, normRoot.length() - 1);
        }

        String relPath = "";
        String lowerPath = localPath.toLowerCase(Locale.ROOT);
        String lowerRoot = normRoot.toLowerCase(Locale.ROOT);

        if (!normRoot.isEmpty() && lowerPath.startsWith(lowerRoot + "/")) {
            relPath = localPath.substring(normRoot.length() + 1);
        } else {
            String[] variants = new String[] { "a + músicas", "a + musicas", "a+músicas", Prefs.FOLDER_MARKER.toLowerCase(Locale.ROOT) };
            for (String v : variants) {
                String marker = "/" + v + "/";
                int idx = lowerPath.indexOf(marker);
                if (idx >= 0) {
                    relPath = localPath.substring(idx + marker.length());
                    break;
                } else if (lowerPath.startsWith(v + "/")) {
                    relPath = localPath.substring(v.length() + 1);
                    break;
                }
            }
        }

        String fileName = "";
        if (!localPath.isEmpty()) {
            int slash = localPath.lastIndexOf('/');
            fileName = slash >= 0 ? localPath.substring(slash + 1) : localPath;
        }
        if (relPath.isEmpty() && !fileName.isEmpty()) {
            relPath = fileName;
        }

        String title = fallbackTitle == null ? "" : fallbackTitle.trim();
        if (title.isEmpty() && !fileName.isEmpty()) {
            String ext = getExtLower(fileName);
            title = ext.isEmpty() ? fileName : fileName.substring(0, fileName.length() - ext.length());
        }

        JSONObject obj = new JSONObject();
        try {
            obj.put("relPath", relPath);
            obj.put("fileName", fileName);
            obj.put("title", title);
        } catch (Exception ignored) {}
        return obj;
    }

    public static final class ResolveResult {
        public final List<File> files;
        public final int adjustedIndex;

        public ResolveResult(List<File> files, int adjustedIndex) {
            this.files = files;
            this.adjustedIndex = adjustedIndex;
        }
    }

    private static final class MusicIndex {
        final Map<String, File> byRelLower = new HashMap<>();
        final Map<String, File> byFileLower = new HashMap<>();
        final Map<String, File> byStemNorm = new HashMap<>();
    }

    private static MusicIndex buildIndex(File root) {
        MusicIndex idx = new MusicIndex();
        if (root == null || !root.exists() || !root.isDirectory()) {
            return idx;
        }
        walkDir(root, root.getAbsolutePath(), idx);
        return idx;
    }

    private static void walkDir(File dir, String rootPath, MusicIndex idx) {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            String name = f.getName();
            if (name.startsWith(".")) continue;
            if (f.isDirectory()) {
                walkDir(f, rootPath, idx);
            } else if (isMediaFile(name)) {
                String full = f.getAbsolutePath();
                if (full.length() > rootPath.length() + 1) {
                    String rel = full.substring(rootPath.length() + 1).replace('\\', '/').toLowerCase(Locale.ROOT);
                    idx.byRelLower.put(rel, f);
                }
                String lowerName = name.toLowerCase(Locale.ROOT);
                if (!idx.byFileLower.containsKey(lowerName)) {
                    idx.byFileLower.put(lowerName, f);
                }
                String norm = normalizeTitle(name);
                if (!norm.isEmpty() && !idx.byStemNorm.containsKey(norm)) {
                    idx.byStemNorm.put(norm, f);
                }
            }
        }
    }

    public static ResolveResult resolveItems(String musicRootPath, JSONArray items, int currentIndex) {
        List<File> resolved = new ArrayList<>();
        if (items == null || items.length() == 0) {
            return new ResolveResult(resolved, 0);
        }
        File root = new File(musicRootPath);
        MusicIndex idx = null;
        int adjustedIndex = 0;

        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            String relPath = item.optString("relPath", "").replace('\\', '/');
            while (relPath.startsWith("/")) relPath = relPath.substring(1);
            String fileName = item.optString("fileName", "");
            String title = item.optString("title", "");

            File matched = null;

            // Tier 1: exact relative path with canonical root containment check
            if (!relPath.isEmpty() && !relPath.contains("..")) {
                File candidate = new File(root, relPath);
                try {
                    String canonRoot = root.getCanonicalPath();
                    String canonCand = candidate.getCanonicalPath();
                    if ((canonCand.equals(canonRoot) || canonCand.startsWith(canonRoot + File.separator))
                            && candidate.exists() && candidate.isFile()) {
                        matched = candidate;
                    }
                } catch (Exception ignored) {}
            }

            // Tier 2: case-insensitive relative path
            if (matched == null && !relPath.isEmpty()) {
                if (idx == null) idx = buildIndex(root);
                matched = idx.byRelLower.get(relPath.toLowerCase(Locale.ROOT));
            }

            // Tier 3: filename match
            if (matched == null && !fileName.isEmpty()) {
                if (idx == null) idx = buildIndex(root);
                matched = idx.byFileLower.get(fileName.toLowerCase(Locale.ROOT));
            }

            // Tier 4: normalized title match
            if (matched == null) {
                if (idx == null) idx = buildIndex(root);
                String[] cands = new String[] { fileName, title, new File(relPath).getName() };
                for (String c : cands) {
                    String norm = normalizeTitle(c);
                    if (!norm.isEmpty() && idx.byStemNorm.containsKey(norm)) {
                        matched = idx.byStemNorm.get(norm);
                        break;
                    }
                }
            }

            if (matched != null) {
                if (i == currentIndex) {
                    adjustedIndex = resolved.size();
                } else if (i < currentIndex && adjustedIndex < resolved.size()) {
                    adjustedIndex = resolved.size();
                }
                resolved.add(matched);
            }
        }

        if (adjustedIndex >= resolved.size()) {
            adjustedIndex = 0;
        }
        return new ResolveResult(resolved, adjustedIndex);
    }
}
