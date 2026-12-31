package com.amusicas.vlcsync;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_PERMS = 101;
    private static final int REQ_PICK_FOLDER = 102;

    private TextView txtPhoneIp;
    private TextView txtPermStatus;
    private Button btnPermNotif;
    private Button btnPermMedia;
    private Button btnPermAllFiles;
    private TextView txtLocalStatus;
    private TextView txtPcStatus;
    private EditText edtMusicRoot;
    private EditText edtPcIp;
    private EditText edtSyncToken;
    private RadioButton rbPause;
    private RadioButton rbClose;
    private Switch swKeepService;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            refreshStatusAsync();
            handler.postDelayed(this, 3000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LanNode.ensureStarted(this);
        if (Prefs.getKeepService(this)) {
            SyncForegroundService.start(this);
        }
        setContentView(buildUi());
        loadPrefsToUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionButtons();
        handler.post(pollTask);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(pollTask);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable roundedBox(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) gd.setStroke(dp(1), strokeColor);
        return gd;
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0F1117"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(28), dp(18), dp(28));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("🎬 A+Musicas VLC Sync");
        title.setTextColor(Color.parseColor("#E6EBF5"));
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        txtPhoneIp = new TextView(this);
        txtPhoneIp.setTextColor(Color.parseColor("#8B95A8"));
        txtPhoneIp.setTextSize(13);
        txtPhoneIp.setPadding(0, dp(4), 0, dp(16));
        root.addView(txtPhoneIp);

        // Big Action Buttons
        Button btnPull = makeBigButton("💻➡️📱  Puxar do PC para o Celular", "#FF7A00");
        btnPull.setOnClickListener(v -> LanNode.pullFromPcAsync(this, this::refreshStatusAsync));
        root.addView(btnPull);

        addSpacer(root, 10);

        Button btnPush = makeBigButton("📱➡️💻  Enviar do Celular para o PC", "#2F81F7");
        btnPush.setOnClickListener(v -> LanNode.pushToPcAsync(this, this::refreshStatusAsync));
        root.addView(btnPush);

        addSpacer(root, 10);

        Button btnShutdown = makeBigButton("⏻  Desligar (Bloquear Rede e Sair)", "#D73A49");
        btnShutdown.setOnClickListener(v -> shutdownAll());
        root.addView(btnShutdown);

        addSpacer(root, 16);

        // Permissions Card
        LinearLayout permCard = makeCard();
        permCard.addView(makeSectionTitle("PERMISSÕES NECESSÁRIAS"));
        txtPermStatus = makeBodyText("Verificando permissões...");
        permCard.addView(txtPermStatus);

        btnPermNotif = makeSmallButton("1. Permitir Acesso à Sessão do VLC", "#252B3B");
        btnPermNotif.setOnClickListener(v ->
                startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        );
        addSpacer(permCard, 8);
        permCard.addView(btnPermNotif);

        btnPermMedia = makeSmallButton("2. Permitir Acesso à Mídia / Notificação", "#252B3B");
        btnPermMedia.setOnClickListener(v -> requestRuntimePermissions());
        addSpacer(permCard, 8);
        permCard.addView(btnPermMedia);

        btnPermAllFiles = makeSmallButton("3. Permitir Acesso a Todos os Arquivos", "#252B3B");
        btnPermAllFiles.setOnClickListener(v -> requestAllFilesPermission());
        addSpacer(permCard, 8);
        permCard.addView(btnPermAllFiles);
        root.addView(permCard);

        addSpacer(root, 14);

        // Status Card
        LinearLayout stCard = makeCard();
        stCard.addView(makeSectionTitle("STATUS AO VIVO"));
        txtLocalStatus = makeBodyText("📱 Celular: verificando...");
        stCard.addView(txtLocalStatus);
        addSpacer(stCard, 8);
        txtPcStatus = makeBodyText("💻 PC: procurando na rede Wi-Fi...");
        stCard.addView(txtPcStatus);
        root.addView(stCard);

        addSpacer(root, 14);

        // Settings Card
        LinearLayout cfgCard = makeCard();
        cfgCard.addView(makeSectionTitle("CONFIGURAÇÕES"));

        cfgCard.addView(makeLabel("Pasta espelhada de músicas/vídeos no celular:"));
        LinearLayout folderRow = new LinearLayout(this);
        folderRow.setOrientation(LinearLayout.HORIZONTAL);
        edtMusicRoot = makeEditText("/storage/emulated/0/A + Músicas");
        edtMusicRoot.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        View folderGap = new View(this);
        folderGap.setLayoutParams(new LinearLayout.LayoutParams(dp(8), 1));
        Button btnPickFolder = makeSmallButton("📂 Escolher", "#2F81F7");
        btnPickFolder.setOnClickListener(v -> openFolderPicker());
        folderRow.addView(edtMusicRoot);
        folderRow.addView(folderGap);
        folderRow.addView(btnPickFolder);
        cfgCard.addView(folderRow);

        addSpacer(cfgCard, 10);
        cfgCard.addView(makeLabel("Token / PIN de pareamento (mesmo valor do PC):"));
        edtSyncToken = makeEditText("Cole o token do painel do PC");
        edtSyncToken.setInputType(InputType.TYPE_CLASS_TEXT);
        cfgCard.addView(edtSyncToken);

        addSpacer(cfgCard, 10);
        cfgCard.addView(makeLabel("IP do PC (vazio = descoberta automática no Wi-Fi):"));
        edtPcIp = makeEditText("Automático (ex: 192.168.1.10)");
        edtPcIp.setInputType(InputType.TYPE_CLASS_TEXT);
        cfgCard.addView(edtPcIp);

        addSpacer(cfgCard, 10);
        cfgCard.addView(makeLabel("Ao transferir, o que fazer no VLC do outro dispositivo?"));
        RadioGroup rg = new RadioGroup(this);
        rg.setOrientation(RadioGroup.VERTICAL);
        rbPause = new RadioButton(this);
        rbPause.setText("Apenas Pausar o VLC");
        rbPause.setTextColor(Color.parseColor("#E6EBF5"));
        rbClose = new RadioButton(this);
        rbClose.setText("Fechar / Parar o VLC automaticamente");
        rbClose.setTextColor(Color.parseColor("#E6EBF5"));
        rg.addView(rbPause);
        rg.addView(rbClose);
        cfgCard.addView(rg);

        addSpacer(cfgCard, 10);
        swKeepService = new Switch(this);
        swKeepService.setText("Manter serviço ativo no Wi-Fi (para o PC puxar)");
        swKeepService.setTextColor(Color.parseColor("#E6EBF5"));
        cfgCard.addView(swKeepService);

        addSpacer(cfgCard, 12);
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnSave = makeSmallButton("Salvar", "#2EA043");
        btnSave.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnSave.setOnClickListener(v -> savePrefsFromUi());

        View gap = new View(this);
        gap.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1));

        Button btnDiscover = makeSmallButton("Procurar PC", "#252B3B");
        btnDiscover.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnDiscover.setOnClickListener(v -> {
            LanNode.triggerDiscoveryAsync(this);
            LanNode.showToast(this, "Procurando PC no Wi-Fi...");
            handler.postDelayed(this::refreshStatusAsync, 700);
        });

        btnRow.addView(btnSave);
        btnRow.addView(gap);
        btnRow.addView(btnDiscover);
        cfgCard.addView(btnRow);

        root.addView(cfgCard);

        addSpacer(root, 12);
        TextView tip = new TextView(this);
        tip.setText("Dica: Você também pode adicionar os botões rápidos \"Puxar VLC do PC\" e \"Enviar p/ VLC PC\" na barra de atalhos do Android (puxando a barra de notificações duas vezes e clicando no lápis de editar).");
        tip.setTextColor(Color.parseColor("#8B95A8"));
        tip.setTextSize(12);
        root.addView(tip);

        return scroll;
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(roundedBox(Color.parseColor("#181C26"), Color.parseColor("#2A3142"), 12));
        return card;
    }

    private TextView makeSectionTitle(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(Color.parseColor("#8B95A8"));
        tv.setTextSize(12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, dp(8));
        return tv;
    }

    private TextView makeLabel(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(Color.parseColor("#A5B0C2"));
        tv.setTextSize(13);
        tv.setPadding(0, 0, 0, dp(4));
        return tv;
    }

    private TextView makeBodyText(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(Color.parseColor("#E6EBF5"));
        tv.setTextSize(14);
        return tv;
    }

    private EditText makeEditText(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#5C667A"));
        et.setTextColor(Color.parseColor("#E6EBF5"));
        et.setTextSize(14);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        et.setBackground(roundedBox(Color.parseColor("#0F131C"), Color.parseColor("#2A3142"), 8));
        return et;
    }

    private Button makeBigButton(String text, String colorHex) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(16), dp(16), dp(16));
        b.setBackground(roundedBox(Color.parseColor(colorHex), 0, 12));
        return b;
    }

    private Button makeSmallButton(String text, String colorHex) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14);
        b.setPadding(dp(12), dp(10), dp(12), dp(10));
        b.setBackground(roundedBox(Color.parseColor(colorHex), Color.parseColor("#2A3142"), 8));
        return b;
    }

    private void addSpacer(LinearLayout parent, int heightDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        parent.addView(v);
    }

    private void loadPrefsToUi() {
        txtPhoneIp.setText("IP deste celular: " + LanNode.getLocalIpAddress() + ":47822");
        edtMusicRoot.setText(Prefs.getMusicRoot(this));
        edtPcIp.setText(Prefs.getManualPcIp(this));
        edtSyncToken.setText(Prefs.getSyncToken(this));
        if ("close".equals(Prefs.getStopMode(this))) {
            rbClose.setChecked(true);
        } else {
            rbPause.setChecked(true);
        }
        swKeepService.setChecked(Prefs.getKeepService(this));
    }

    private void shutdownAll() {
        Prefs.setKeepService(this, false);
        stopService(new Intent(this, SyncForegroundService.class));
        LanNode.stopAll();
        LanNode.showToast(this, "Serviço desligado. Tráfego de rede bloqueado.");
        finishAndRemoveTask();
    }

    private void savePrefsFromUi() {
        Prefs.setMusicRoot(this, edtMusicRoot.getText().toString());
        Prefs.setManualPcIp(this, edtPcIp.getText().toString());
        Prefs.setSyncToken(this, edtSyncToken.getText().toString());
        Prefs.setStopMode(this, rbClose.isChecked() ? "close" : "pause");
        boolean keep = swKeepService.isChecked();
        Prefs.setKeepService(this, keep);
        if (keep) {
            SyncForegroundService.start(this);
        } else {
            stopService(new Intent(this, SyncForegroundService.class));
        }
        LanNode.showToast(this, "Configurações salvas!");
        refreshStatusAsync();
    }

    private void updatePermissionButtons() {
        boolean notifOk = VlcBridge.isNotificationAccessEnabled(this);
        boolean mediaOk = hasMediaPermissions();
        boolean allFilesOk = hasAllFilesPermission();
        btnPermNotif.setText(notifOk ? "✅ 1. Acesso à Sessão do VLC (Ativo)" : "1. Permitir Acesso à Sessão do VLC");
        btnPermMedia.setText(mediaOk ? "✅ 2. Acesso à Mídia / Notificação (Ativo)" : "2. Permitir Acesso à Mídia / Notificação");
        btnPermAllFiles.setVisibility(Build.VERSION.SDK_INT >= 30 ? View.VISIBLE : View.GONE);
        btnPermAllFiles.setText(allFilesOk ? "✅ 3. Acesso a Todos os Arquivos (Ativo)" : "3. Permitir Acesso a Todos os Arquivos");
        if (notifOk && mediaOk && allFilesOk) {
            txtPermStatus.setText("✅ Todas as permissões estão ativas! (Toque abaixo se quiser rever)");
            txtPermStatus.setTextColor(Color.parseColor("#7EE787"));
        } else {
            txtPermStatus.setText("⚠️ Ative todas as permissões abaixo para ler a fila do VLC e encontrar suas músicas:");
            txtPermStatus.setTextColor(Color.parseColor("#FFA657"));
        }
    }

    private boolean hasAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return true;
    }

    private void requestAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        }
    }

    private void openFolderPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_PICK_FOLDER);
        } catch (Exception e) {
            LanNode.showToast(this, "Não foi possível abrir o seletor de pastas: " + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_FOLDER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri treeUri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            String resolvedPath = resolveTreeUriToPath(treeUri);
            if (resolvedPath != null && !resolvedPath.isEmpty()) {
                edtMusicRoot.setText(resolvedPath);
                Prefs.setMusicRoot(this, resolvedPath);
                LanNode.showToast(this, "Pasta selecionada: " + resolvedPath);
            } else {
                LanNode.showToast(this, "Não consegui converter esta pasta. Tente escolher dentro do Armazenamento Interno ou Cartão SD.");
            }
        }
    }

    private String resolveTreeUriToPath(Uri treeUri) {
        try {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            if (docId == null) return null;
            int colon = docId.indexOf(':');
            if (colon < 0) return null;
            String volume = docId.substring(0, colon);
            String rel = docId.substring(colon + 1);
            if ("primary".equalsIgnoreCase(volume)) {
                String base = Environment.getExternalStorageDirectory().getAbsolutePath();
                return rel.isEmpty() ? base : base + "/" + rel;
            }
            return rel.isEmpty() ? "/storage/" + volume : "/storage/" + volume + "/" + rel;
        } catch (Exception e) {
            return null;
        }
    }

    private boolean hasMediaPermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            return checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED;
        }
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestRuntimePermissions() {
        List<String> req = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            req.add(Manifest.permission.READ_MEDIA_VIDEO);
            req.add(Manifest.permission.READ_MEDIA_AUDIO);
            req.add(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            req.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            if (Build.VERSION.SDK_INT <= 29) {
                req.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            }
        }
        requestPermissions(req.toArray(new String[0]), REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS) {
            updatePermissionButtons();
        }
    }

    private String fmtMs(long ms) {
        long s = Math.max(0L, ms / 1000L);
        return String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    private void refreshStatusAsync() {
        new Thread(() -> {
            JSONObject local = VlcBridge.readState(this);
            final String localLine;
            if (!local.optBoolean("ok", false)) {
                localLine = "📱 Celular: " + local.optString("error", "erro");
            } else if (!local.optBoolean("hasMedia", false)) {
                localLine = "📱 Celular: nada tocando no VLC agora";
            } else {
                String st = local.optBoolean("playing") ? "Tocando" : "Pausado";
                int total = local.optJSONArray("items") != null ? local.optJSONArray("items").length() : 0;
                localLine = "📱 Celular (" + st + "): " + local.optString("currentTitle")
                        + " [" + fmtMs(local.optLong("positionMs")) + "] • " + total + " item(ns)";
            }

            String pcLine;
            try {
                JSONObject pc = LanNode.fetchPcStateSync(this);
                String ip = Prefs.getEffectivePcIp(this);
                if (!pc.optBoolean("vlcRunning", false)) {
                    pcLine = "💻 PC (" + ip + "): conectado (VLC fechado — abre ao enviar)";
                } else if (!pc.optBoolean("hasMedia", false)) {
                    pcLine = "💻 PC (" + ip + "): VLC aberto (fila vazia)";
                } else {
                    String st = pc.optBoolean("playing") ? "Tocando" : "Pausado";
                    int total = pc.optJSONArray("items") != null ? pc.optJSONArray("items").length() : 0;
                    pcLine = "💻 PC (" + ip + " • " + st + "): " + pc.optString("currentTitle")
                            + " [" + fmtMs(pc.optLong("positionMs")) + "] • " + total + " item(ns)";
                }
            } catch (Exception e) {
                pcLine = "💻 PC: " + e.getMessage();
            }

            final String finalPcLine = pcLine;
            handler.post(() -> {
                txtPhoneIp.setText("IP deste celular: " + LanNode.getLocalIpAddress() + ":47822");
                txtLocalStatus.setText(localLine);
                txtPcStatus.setText(finalPcLine);
            });
        }, "AMusicasRefresh").start();
    }
}
