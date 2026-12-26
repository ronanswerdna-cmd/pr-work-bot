package com.ronan.prwork;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    private WebView webViewPr;
    private WebView webViewIg;
    private LinearLayout dashboardLayout;
    private LinearLayout splashLayout;
    private FrameLayout webModalContainer;

    private Button btnConnectPr;
    private Button btnConnectIg;
    private Button btnStartBot;
    private TextView txtCounter;
    private TextView txtStatus;

    private boolean prConnected = false;
    private boolean igConnected = false;
    private boolean botRunning = false;
    private int completedTasks = 0;

    private PowerManager.WakeLock wakeLock;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public class BotBridge {
        @JavascriptInterface
        public void onTaskCompleted() {
            mainHandler.post(() -> {
                completedTasks++;
                txtCounter.setText("Tâche " + completedTasks + " terminée");
                txtStatus.setText("En cours en arrière-plan • Rythme : 30s - 55s / tâche");
            });
        }

        @JavascriptInterface
        public void updateLog(String msg) {
            mainHandler.post(() -> txtStatus.setText(msg));
        }
    }

    private final String IG_FOLLOW_SCRIPT =
        "(function() {" +
        "  let essais = 0;" +
        "  const timer = setInterval(() => {" +
        "    essais++;" +
        "    const boutons = document.querySelectorAll('button, div[role=\"button\"]');" +
        "    for (let btn of boutons) {" +
        "      if (!btn.innerText || btn.offsetParent === null) continue;" +
        "      const txt = btn.innerText.trim().toLowerCase();" +
        "      if (txt === 's’abonner' || txt === \"s'abonner\" || txt === 'follow') {" +
        "        btn.click();" +
        "        clearInterval(timer);" +
        "        return;" +
        "      }" +
        "      if (txt === 'suivi(e)' || txt === 'following' || txt === 'demandé' || txt === 'requested') {" +
        "        clearInterval(timer);" +
        "        return;" +
        "      }" +
        "    }" +
        "    if (essais > 15) clearInterval(timer);" +
        "  }, 1000);" +
        "})();";

    private final String PR_BOT_SCRIPT =
        "window.prBotActive = true;" +
        "if (!window.prBotInterval) {" +
        "  let enAttente = false;" +
        "  function cliquerBouton(textes) {" +
        "    const boutons = document.querySelectorAll('button, a, div[role=\"button\"]');" +
        "    for (let btn of boutons) {" +
        "      if (!btn.innerText || btn.disabled || btn.offsetParent === null) continue;" +
        "      const contenu = btn.innerText.trim().toLowerCase();" +
        "      for (let t of textes) {" +
        "        if (t === 'commencer' && contenu.includes('dans')) continue;" +
        "        if (contenu.includes(t.toLowerCase())) { btn.click(); return true; }" +
        "      }" +
        "    }" +
        "    return false;" +
        "  }" +
        "  window.prBotInterval = setInterval(() => {" +
        "    if (!window.prBotActive || enAttente) return;" +
        "    if (cliquerBouton(['Tâche suivante'])) {" +
        "      if (window.AndroidBot) window.AndroidBot.onTaskCompleted();" +
        "      let pauseEntreTaches = Math.floor(Math.random() * 10000) + 12000;" +
        "      if (window.AndroidBot) window.AndroidBot.updateLog('Pause sécurité avant tâche suivante (' + Math.round(pauseEntreTaches/1000) + 's)...');" +
        "      enAttente = true; setTimeout(() => { enAttente = false; }, pauseEntreTaches); return;" +
        "    }" +
        "    const btnRev = Array.from(document.querySelectorAll('button')).find(b => b.innerText && b.innerText.trim().toLowerCase() === 'revérifier' && !b.disabled);" +
        "    if (btnRev) {" +
        "      btnRev.click(); enAttente = true; setTimeout(() => { enAttente = false; }, 3000); return;" +
        "    }" +
        "    if (cliquerBouton(['Vérifier mon abonnement'])) {" +
        "      if (window.AndroidBot) window.AndroidBot.updateLog('Vérification de l\\'abonnement sur pr.social...');" +
        "      enAttente = true; setTimeout(() => { enAttente = false; }, 3000); return;" +
        "    }" +
        "    if (cliquerBouton(['Commencer'])) {" +
        "      let attenteAb = Math.floor(Math.random() * 12000) + 18000;" +
        "      if (window.AndroidBot) window.AndroidBot.updateLog('Abonnement Instagram en arrière-plan (' + Math.round(attenteAb/1000) + 's)...');" +
        "      enAttente = true; setTimeout(() => { enAttente = false; }, attenteAb); return;" +
        "    }" +
        "    const taches = document.querySelectorAll('div, a');" +
        "    for (let el of taches) {" +
        "      if (el.innerText && el.innerText.includes('Abonnement sur') && el.innerText.includes('$0.')) {" +
        "        if (el.offsetHeight > 40 && el.offsetHeight < 120) {" +
        "          if (window.AndroidBot) window.AndroidBot.updateLog('Ouverture d\\'une nouvelle tâche...');" +
        "          el.click(); enAttente = true; setTimeout(() => { enAttente = false; }, 2500); return;" +
        "        }" +
        "      }" +
        "    }" +
        "  }, 1500);" +
        "}";
    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        try { wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PRWork::BotWakeLock"); } catch (Exception e) {}

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#F4F6F9"));

        // --- VUE PRINCIPALE (TABLEAU DE BORD) ---
        dashboardLayout = new LinearLayout(this);
        dashboardLayout.setOrientation(LinearLayout.VERTICAL);
        dashboardLayout.setPadding(48, 56, 48, 48);
        dashboardLayout.setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView headerLogo = new ImageView(this);
        headerLogo.setImageResource(R.drawable.logo_pr);
        headerLogo.setLayoutParams(new LinearLayout.LayoutParams(160, 160));
        dashboardLayout.addView(headerLogo);

        TextView title = new TextView(this);
        title.setText("PR WORK AUTOMATION");
        title.setTextSize(20);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(Color.parseColor("#1A1A1A"));
        title.setPadding(0, 16, 0, 36);
        dashboardLayout.addView(title);

        btnConnectPr = creerBoutonCarte("1. Connecter PR.SOCIAL  (Non connecté)", "#FFFFFF", "#1A1A1A");
        btnConnectPr.setOnClickListener(v -> ouvrirFenetreConnexion(webViewPr));
        dashboardLayout.addView(btnConnectPr);

        View space1 = new View(this);
        space1.setLayoutParams(new LinearLayout.LayoutParams(1, 28));
        dashboardLayout.addView(space1);

        btnConnectIg = creerBoutonCarte("2. Connecter INSTAGRAM  (Non connecté)", "#FFFFFF", "#1A1A1A");
        btnConnectIg.setOnClickListener(v -> ouvrirFenetreConnexion(webViewIg));
        dashboardLayout.addView(btnConnectIg);

        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(40, 44, 40, 44);
        statusCard.setGravity(Gravity.CENTER);
        statusCard.setBackground(creerFondArrondi("#FFFFFF", 28));
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardParams.setMargins(0, 48, 0, 48);
        statusCard.setLayoutParams(cardParams);

        txtCounter = new TextView(this);
        txtCounter.setText("Tâche 0 terminée");
        txtCounter.setTextSize(26);
        txtCounter.setTypeface(null, Typeface.BOLD);
        txtCounter.setTextColor(Color.parseColor("#FF5722"));
        txtCounter.setGravity(Gravity.CENTER);
        statusCard.addView(txtCounter);

        txtStatus = new TextView(this);
        txtStatus.setText("Veuillez connecter les 2 comptes ci-dessus pour activer le bot.");
        txtStatus.setTextSize(14);
        txtStatus.setTextColor(Color.parseColor("#666666"));
        txtStatus.setGravity(Gravity.CENTER);
        txtStatus.setPadding(0, 16, 0, 0);
        statusCard.addView(txtStatus);

        dashboardLayout.addView(statusCard);

        btnStartBot = new Button(this);
        btnStartBot.setText("▶ DÉMARRER LE BOT");
        btnStartBot.setTextSize(16);
        btnStartBot.setTypeface(null, Typeface.BOLD);
        btnStartBot.setEnabled(false);
        btnStartBot.setBackground(creerFondArrondi("#BDBDBD", 24));
        btnStartBot.setTextColor(Color.parseColor("#757575"));
        btnStartBot.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 145
        ));

        btnStartBot.setOnClickListener(v -> basculerBot());
        dashboardLayout.addView(btnStartBot);

        root.addView(dashboardLayout);
        // --- CONTENEUR DES WEBVIEWS ---
        webModalContainer = new FrameLayout(this);
        webModalContainer.setVisibility(View.GONE);
        webModalContainer.setBackgroundColor(Color.WHITE);

        webViewPr = new WebView(this);
        configurerWebView(webViewPr);
        webViewPr.addJavascriptInterface(new BotBridge(), "AndroidBot");

        webViewIg = new WebView(this);
        configurerWebView(webViewIg);

        webViewPr.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (url.contains("instagram.com")) {
                    webViewIg.loadUrl(url);
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                CookieManager.getInstance().flush();
                verifierConnexions();
                if (botRunning) {
                    webViewPr.evaluateJavascript(PR_BOT_SCRIPT, null);
                }
            }
        });

        webViewPr.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                WebView tempWebView = new WebView(MainActivity.this);
                tempWebView.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                        webViewIg.loadUrl(request.getUrl().toString());
                        return true;
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(tempWebView);
                resultMsg.sendToTarget();
                return true;
            }
        });

        webViewIg.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                CookieManager.getInstance().flush();
                verifierConnexions();
                if (botRunning && url.contains("instagram.com") && !url.contains("/accounts/login")) {
                    mainHandler.postDelayed(() -> webViewIg.evaluateJavascript(IG_FOLLOW_SCRIPT, null), 2000);
                }
            }
        });

        Button btnFermerConnexion = new Button(this);
        btnFermerConnexion.setText("✔ TERMINÉ / RETOUR AU TABLEAU DE BORD");
        btnFermerConnexion.setBackgroundColor(Color.parseColor("#2E7D32"));
        btnFermerConnexion.setTextColor(Color.WHITE);
        FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        closeParams.gravity = Gravity.BOTTOM;
        btnFermerConnexion.setLayoutParams(closeParams);
        btnFermerConnexion.setOnClickListener(v -> {
            webModalContainer.setVisibility(View.GONE);
            verifierConnexions();
        });

        webModalContainer.addView(webViewPr);
        webModalContainer.addView(webViewIg);
        webModalContainer.addView(btnFermerConnexion);
        root.addView(webModalContainer);

        // --- ÉCRAN D'OUVERTURE AVEC VOTRE LOGO PR TEAM ---
        splashLayout = new LinearLayout(this);
        splashLayout.setOrientation(LinearLayout.VERTICAL);
        splashLayout.setBackgroundColor(Color.parseColor("#18191B"));
        splashLayout.setGravity(Gravity.CENTER);

        ImageView splashLogo = new ImageView(this);
        splashLogo.setImageResource(R.drawable.logo_pr);
        splashLogo.setLayoutParams(new LinearLayout.LayoutParams(320, 320));
        splashLayout.addView(splashLogo);

        TextView splashText = new TextView(this);
        splashText.setText("PR TEAM");
        splashText.setTextColor(Color.parseColor("#FF6D00"));
        splashText.setTextSize(24);
        splashText.setTypeface(null, Typeface.BOLD);
        splashText.setPadding(0, 32, 0, 0);
        splashLayout.addView(splashText);

        root.addView(splashLayout);
        setContentView(root);

        mainHandler.postDelayed(() -> splashLayout.setVisibility(View.GONE), 2000);

        webViewPr.loadUrl("https://pr.social");
        webViewIg.loadUrl("https://instagram.com");
    }

    private void ouvrirFenetreConnexion(WebView cible) {
        webViewPr.setVisibility(cible == webViewPr ? View.VISIBLE : View.GONE);
        webViewIg.setVisibility(cible == webViewIg ? View.VISIBLE : View.GONE);
        webModalContainer.setVisibility(View.VISIBLE);
    }

    private void verifierConnexions() {
        CookieManager cm = CookieManager.getInstance();
        String igCookies = cm.getCookie("https://instagram.com");
        String prCookies = cm.getCookie("https://pr.social");

        if (igCookies != null && (igCookies.contains("sessionid=") || igCookies.contains("ds_user_id="))) {
            igConnected = true;
            btnConnectIg.setText("2. INSTAGRAM  ● Connecté");
            btnConnectIg.setTextColor(Color.parseColor("#2E7D32"));
        }

        String prUrl = webViewPr.getUrl();
        if ((prCookies != null && prCookies.length() > 20 && prUrl != null && !prUrl.contains("login")) || (prUrl != null && prUrl.contains("/tasks"))) {
            prConnected = true;
            btnConnectPr.setText("1. PR.SOCIAL  ● Connecté");
            btnConnectPr.setTextColor(Color.parseColor("#2E7D32"));
        }

        if (prConnected && igConnected && !botRunning) {
            btnStartBot.setEnabled(true);
            btnStartBot.setBackground(creerFondArrondi("#FF5722", 24));
            btnStartBot.setTextColor(Color.WHITE);
            txtStatus.setText("Prêt ! Appuyez sur Démarrer pour lancer le bot en arrière-plan.");
        }
    }

    private void basculerBot() {
        botRunning = !botRunning;
        if (botRunning) {
            try { if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire(4 * 60 * 60 * 1000L); } catch (Exception e) {}
            btnStartBot.setText("⏹ ARRÊTER LE BOT");
            btnStartBot.setBackground(creerFondArrondi("#D32F2F", 24));
            txtStatus.setText("Démarrage des tâches en arrière-plan (30s-55s/tâche)...");
            webViewPr.loadUrl("https://pr.social");
        } else {
            try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Exception e) {}
            btnStartBot.setText("▶ DÉMARRER LE BOT");
            btnStartBot.setBackground(creerFondArrondi("#FF5722", 24));
            txtStatus.setText("Bot arrêté à : Tâche " + completedTasks + " terminée.");
            webViewPr.evaluateJavascript("window.prBotActive = false;", null);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configurerWebView(WebView wv) {
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setUserAgentString("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36");
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true);
    }

    private Button creerBoutonCarte(String texte, String bgHex, String textHex) {
        Button b = new Button(this);
        b.setText(texte);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setBackground(creerFondArrondi(bgHex, 24));
        b.setTextColor(Color.parseColor(textHex));
        b.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 135));
        return b;
    }

    private GradientDrawable creerFondArrondi(String hexColor, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(radius);
        shape.setColor(Color.parseColor(hexColor));
        return shape;
    }
}
