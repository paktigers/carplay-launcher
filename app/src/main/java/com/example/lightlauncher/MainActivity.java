package com.example.lightlauncher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.GeolocationPermissions;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Light Launcher: a featherweight, CarPlay-inspired home screen for Android head units.
 *
 * Page 1 (dashboard): Google Maps, turn-by-turn banner, now playing, updates.
 * Page 2 (apps): all apps. Swipe right-to-left to go there.
 * The dock can sit on the left, right, top or bottom, and sizes/theme are adjustable in the launcher settings.
 */
public class MainActivity extends Activity {

    static class AppItem {
        String label;
        String pkg;
        ComponentName cn;
        Bitmap icon;
    }

    private interface IntCb {
        void run(int v);
    }

    private interface BoolCb {
        void run(boolean v);
    }

    private static final String ACTION_INSTALL = "com.example.lightlauncher.INSTALL_RESULT";
    private static final int MAX_DOCK = 5;
    private static final long CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L;
    private static final String MAP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static final String[] DEFAULT_DOCK = {
            "com.google.android.apps.maps",
            "com.waze",
            "com.spotify.music",
            "com.google.android.youtube",
            "com.android.settings"
    };
    private static final String[] MAPS_PKGS = {
            "com.google.android.apps.maps", "com.waze", "com.here.app.maps",
            "com.sygic.aura", "net.osmand", "net.osmand.plus", "ru.yandex.yandexnavi"
    };
    private static final String[] MUSIC_PKGS = {
            "com.spotify.music", "com.google.android.apps.youtube.music",
            "com.google.android.music", "com.android.music"
    };

    // ---- data / state
    private final List<AppItem> apps = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private float d;
    private volatile boolean loading = false;
    private volatile boolean reloadRequested = false;
    private volatile String lastSig = "";

    // ---- user settings
    private int dockPos;      // 0 left, 1 right, 2 top, 3 bottom
    private int iconDp;
    private int dockIconDp;
    private int fontPct;
    private int themeIdx;
    private boolean clock24;
    private boolean showMap;

    // ---- views
    private FrameLayout stage;
    private Pager pager;
    private UiKit.Dots dots;
    private LinearLayout dock;
    private UiKit.GlyphButton pageBtn;
    private View settingsView;
    private ScrollView settingsScroll;
    private boolean settingsOpen = false;
    private int currentPage = 0;

    // ---- map
    private WebView mapView;
    private boolean mapActive = false;
    private FrameLayout mapCard;
    private TextView mapMsg;
    private LinearLayout navBanner;
    private ImageView navIcon;
    private TextView navTitle;
    private TextView navText;
    private TextView navSub;
    private boolean askedLocation = false;
    private LinearLayout widgetCol;
    private TextView speedVal;
    private int lastSpeedKmh = -1;
    private boolean locUpdates = false;
    private int appPageCount = 1;
    private int calDay = -1;

    // ---- widgets / wallpaper
    private static final int REQ_BIND = 41;
    private static final int REQ_CONFIG = 42;
    private static final int REQ_WALL = 43;
    private AppWidgetHost widgetHost;
    private AppWidgetManager widgetMgr;
    private boolean hostListening = false;
    private boolean showWidgets = true;
    private int pendingWidgetId = -1;
    private View navIdle;
    private TextView navEnd;

    // ---- built-in live navigation (OpenStreetMap)
    private static final int MODE_GOOGLE = 0;
    private static final int MODE_NAV = 1;
    private int mapMode = MODE_GOOGLE;
    private int mapSource = 0;
    private boolean voiceOn = true;
    private Navigator nav;
    private long lastRerouteMs = 0;
    private boolean arrivalScheduled = false;
    private Location lastFix;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingSpeech;
    private TextView removeZone;
    private int mapType = 0;
    private boolean mapTraffic = false;
    private View mapPanel;
    private EditText destField;

    private final LocationListener locListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            onLocation(location);
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
            // deprecated, unused
        }

        @Override
        public void onProviderEnabled(String provider) {
            // unused
        }

        @Override
        public void onProviderDisabled(String provider) {
            // unused
        }
    };

    // ---- music
    private MediaSessionManager msm;
    private MediaController mc;
    private boolean mediaInit = false;
    private ImageView musicArt;
    private TextView musicTitle;
    private TextView musicArtist;
    private TextView musicApp;
    private UiKit.GlyphButton playBtn;
    private Bitmap placeholderArt;
    private Bitmap navFallback;

    // ---- updates
    private TextView updateStatus;
    private TextView updateInfo;
    private String statusText = "Tap to check for updates";
    private boolean checking = false;
    private Updater.Result pending = null;
    private String repo = "";
    private int currentCode = 1;
    private String currentName = "1.0.1";
    private AlertDialog progressDialog;

    private final BroadcastReceiver installReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = (Intent) intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        MainActivity.this.startActivity(confirm);
                    } catch (Throwable t) {
                        installFailed("could not open the installer");
                    }
                }
            } else if (status == PackageInstaller.STATUS_SUCCESS) {
                toast("Update installed");
            } else {
                String m = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                installFailed(m == null ? "unknown error" : m);
            }
        }
    };

    private final MediaController.Callback mcCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            updateMusicCard();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            updateMusicCard();
        }

        @Override
        public void onSessionDestroyed() {
            mc = null;
            updateMusicCard();
        }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessListener =
            controllers -> pickController(controllers);

    // ------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        d = getResources().getDisplayMetrics().density;
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        readVersionInfo();
        repo = readRepo();
        try {
            widgetMgr = AppWidgetManager.getInstance(this);
            widgetHost = new AppWidgetHost(this, 1024);
        } catch (Throwable t) {
            widgetHost = null;
        }
        buildUi();
        registerReceiver(installReceiver, new IntentFilter(ACTION_INSTALL));
        NavState.onChange = () -> refreshNav();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (widgetHost != null && !hostListening) {
            try {
                widgetHost.startListening();
                hostListening = true;
            } catch (Throwable ignored) {
                // widgets not supported on this firmware
            }
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (widgetHost != null && hostListening) {
            try {
                widgetHost.stopListening();
            } catch (Throwable ignored) {
                // ignore
            }
            hostListening = false;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadApps();
        maybeAutoCheck();
        initMedia();
        refreshNav();
        if (mapView != null) {
            mapView.onResume();
        }
        requestLocationIfNeeded();
        startLocation();
        if (calDay != -1 && calDay != Calendar.getInstance().get(Calendar.DAY_OF_MONTH)) {
            buildUi();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (nav == null) {
            stopLocation();
        }
        if (mapView != null) {
            mapView.onPause();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (settingsOpen) {
            closeSettings();
        }
        if (pager != null) {
            pager.setPage(0, true);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        NavState.onChange = null;
        try {
            unregisterReceiver(installReceiver);
        } catch (Throwable ignored) {
            // not registered
        }
        try {
            if (msm != null && mediaInit) {
                msm.removeOnActiveSessionsChangedListener(sessListener);
            }
            if (mc != null) {
                mc.unregisterCallback(mcCallback);
            }
        } catch (Throwable ignored) {
            // already released
        }
        try {
            if (tts != null) {
                tts.stop();
                tts.shutdown();
            }
        } catch (Throwable ignored) {
            // ignore
        }
        detachMap();
        if (mapView != null) {
            try {
                mapView.destroy();
            } catch (Throwable ignored) {
                // ignore
            }
            mapView = null;
        }
        dismissProgress();
    }

    @Override
    public void onBackPressed() {
        if (settingsOpen) {
            closeSettings();
        } else if (pager != null && pager.getPage() != 0) {
            pager.setPage(0, true);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        loadMap(true);
        startLocation();
    }

    // -------------------------------------------------------------- helpers

    private int dp(int v) {
        return (int) (v * d);
    }

    private float sp(float base) {
        return base * fontPct / 100f;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private TextView text(String s, float baseSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(baseSp));
        if (bold) {
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        return t;
    }

    private void readVersionInfo() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            currentCode = pi.versionCode;
            if (pi.versionName != null) {
                currentName = pi.versionName;
            }
        } catch (Throwable ignored) {
            // keep defaults
        }
    }

    private String readRepo() {
        try {
            ApplicationInfo ai = getPackageManager().getApplicationInfo(getPackageName(), PackageManager.GET_META_DATA);
            if (ai.metaData != null) {
                String r = ai.metaData.getString("update_repo");
                if (r != null && r.indexOf('/') > 0) {
                    return r.trim();
                }
            }
        } catch (Throwable ignored) {
            // not configured
        }
        return "";
    }

    private void loadCfg() {
        dockPos = prefs.getInt("dockPos", 0);
        iconDp = prefs.getInt("iconDp", 112);
        dockIconDp = prefs.getInt("dockIconDp", 56);
        fontPct = prefs.getInt("fontPct", 100);
        themeIdx = prefs.getInt("theme", 0);
        clock24 = prefs.getBoolean("clock24", false);
        showMap = prefs.getBoolean("showMap", true);
        showWidgets = prefs.getBoolean("showWidgets", true);
        mapType = prefs.getInt("mapType", 0);
        mapTraffic = prefs.getBoolean("mapTraffic", false);
        mapSource = prefs.getInt("mapSource", 0);
        voiceOn = prefs.getBoolean("voice", true);
    }

    /** Index of the first app page (clock, dashboard and optionally widgets come before it). */
    private int appStart() {
        return showWidgets ? 3 : 2;
    }

    private void putInt(String k, int v) {
        prefs.edit().putInt(k, v).apply();
    }

    private void putBool(String k, boolean v) {
        prefs.edit().putBoolean(k, v).apply();
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        loadCfg();
        detachMap();
        Bitmap wpBmp = null;
        if (prefs.getBoolean("customWallpaper", false)) {
            try {
                wpBmp = BitmapFactory.decodeFile(new File(getFilesDir(), "wallpaper.jpg").getPath());
            } catch (Throwable ignored) {
                wpBmp = null;
            }
        }
        if (wpBmp == null) {
            wpBmp = UiKit.wallpaper(themeIdx);
        }
        BitmapDrawable wallpaper = new BitmapDrawable(getResources(), wpBmp);
        wallpaper.setFilterBitmap(true);
        getWindow().setBackgroundDrawable(wallpaper);

        boolean sideDock = dockPos == 0 || dockPos == 1;
        stage = new FrameLayout(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(sideDock ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        pager = new Pager(this, d);
        mapActive = false;
        pager.addView(buildClockPage(), new FrameLayout.LayoutParams(MATCH, MATCH));
        pager.addView(buildDashboard(), new FrameLayout.LayoutParams(MATCH, MATCH));
        if (showWidgets) {
            pager.addView(buildWidgetsPage(), new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        if (mapActive) {
            pager.setNoSwipe(mapCard);
            pager.setSwipeOk(widgetCol);
        }
        dots = new UiKit.Dots(this, d);
        dots.setCount(appStart() + appPageCount);
        pager.setPage(currentPage, false);
        dots.setSelectedPage(Math.min(currentPage, pager.getChildCount() - 1));
        pager.setListener(pg -> {
            currentPage = pg;
            dots.setSelectedPage(pg);
            if (pageBtn != null) {
                pageBtn.setKind(pg < appStart() ? UiKit.DOTS : UiKit.HOME);
            }
        });
        pager.setSizeListener(() -> rebuildAppPages());

        FrameLayout pagerWrap = new FrameLayout(this);
        pagerWrap.addView(pager, new FrameLayout.LayoutParams(MATCH, MATCH));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                dp(120), dp(14), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dlp.bottomMargin = dp(6);
        pagerWrap.addView(dots, dlp);

        View dockPanel = buildDockPanel(sideDock);
        LinearLayout.LayoutParams dockLp;
        LinearLayout.LayoutParams pagerLp;
        if (sideDock) {
            dockLp = new LinearLayout.LayoutParams(dp(Math.max(88, dockIconDp + 32)), MATCH);
            pagerLp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        } else {
            dockLp = new LinearLayout.LayoutParams(MATCH, dp(Math.max(80, dockIconDp + 28)));
            pagerLp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        }
        if (dockPos == 0) {
            dockLp.setMargins(dp(10), dp(10), dp(2), dp(10));
        } else if (dockPos == 1) {
            dockLp.setMargins(dp(2), dp(10), dp(10), dp(10));
        } else if (dockPos == 2) {
            dockLp.setMargins(dp(10), dp(10), dp(10), dp(2));
        } else {
            dockLp.setMargins(dp(10), dp(2), dp(10), dp(10));
        }
        if (dockPos == 0 || dockPos == 2) {
            root.addView(dockPanel, dockLp);
            root.addView(pagerWrap, pagerLp);
        } else {
            root.addView(pagerWrap, pagerLp);
            root.addView(dockPanel, dockLp);
        }
        stage.addView(root, new FrameLayout.LayoutParams(MATCH, MATCH));

        removeZone = text("Drop here to remove from dock", 15, 0xFF111827, true);
        removeZone.setGravity(Gravity.CENTER);
        removeZone.setPadding(dp(22), dp(12), dp(22), dp(12));
        removeZone.setBackground(UiKit.frost(dp(24), d));
        removeZone.setAlpha(0f);
        removeZone.setOnDragListener((vw, e) -> onRemoveDrag(e));
        FrameLayout.LayoutParams rzl = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        rzl.topMargin = dp(18);
        stage.addView(removeZone, rzl);

        settingsView = null;
        settingsScroll = null;
        if (settingsOpen) {
            settingsView = buildSettings();
            stage.addView(settingsView, new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        setContentView(stage);

        buildDock();
        if (updateStatus != null) {
            updateStatus.setText(statusText);
        }
        refreshNav();
        updateMusicCard();
    }

    private void detachMap() {
        if (mapView != null && mapView.getParent() instanceof ViewGroup) {
            ((ViewGroup) mapView.getParent()).removeView(mapView);
        }
    }

    private View buildDockPanel(boolean vertical) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        p.setGravity(vertical ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
        p.setBackground(UiKit.rail(dp(26), d));
        if (vertical) {
            p.setPadding(dp(6), dp(14), dp(6), dp(12));
        } else {
            p.setPadding(dp(18), dp(6), dp(12), dp(6));
        }

        LinearLayout timeBox = new LinearLayout(this);
        timeBox.setOrientation(LinearLayout.VERTICAL);
        timeBox.setGravity(Gravity.CENTER);
        String fmt = clock24 ? "HH:mm" : "h:mm";
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour(fmt);
        clock.setFormat24Hour(fmt);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(18));
        clock.setTextColor(Color.WHITE);
        clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clock.setGravity(Gravity.CENTER);
        timeBox.addView(clock, new LinearLayout.LayoutParams(WRAP, WRAP));
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE d MMM");
        date.setFormat24Hour("EEE d MMM");
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(10));
        date.setTextColor(0xFFB8C0D8);
        date.setGravity(Gravity.CENTER);
        timeBox.addView(date, new LinearLayout.LayoutParams(WRAP, WRAP));
        LinearLayout.LayoutParams tlp = vertical
                ? new LinearLayout.LayoutParams(MATCH, WRAP)
                : new LinearLayout.LayoutParams(WRAP, WRAP);
        if (!vertical) {
            tlp.rightMargin = dp(16);
        }
        p.addView(timeBox, tlp);

        dock = new LinearLayout(this);
        dock.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        p.addView(dock, vertical
                ? new LinearLayout.LayoutParams(MATCH, 0, 1f)
                : new LinearLayout.LayoutParams(0, MATCH, 1f));
        dock.setOnDragListener((vw, e) -> onDockDrag(e));

        pageBtn = new UiKit.GlyphButton(this, currentPage < appStart() ? UiKit.DOTS : UiKit.HOME);
        pageBtn.setClickable(true);
        addPressEffect(pageBtn);
        pageBtn.setOnClickListener(vw -> {
            if (pager.getPage() < appStart()) {
                pager.setPage(Math.min(appStart(), pager.getChildCount() - 1), true);
            } else {
                pager.setPage(0, true);
            }
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(dp(46), dp(46));
        UiKit.GlyphButton gear = new UiKit.GlyphButton(this, UiKit.GEAR);
        gear.setClickable(true);
        addPressEffect(gear);
        gear.setOnClickListener(vw -> openSettings());
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(dp(46), dp(46));
        if (vertical) {
            b1.bottomMargin = dp(4);
        } else {
            b1.leftMargin = dp(6);
            b2.leftMargin = dp(6);
        }
        p.addView(pageBtn, b1);
        p.addView(gear, b2);
        return p;
    }

    // ------------------------------------------------------------ dashboard

    private View buildDashboard() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.HORIZONTAL);
        page.setPadding(dp(10), dp(12), dp(10), dp(34));

        // left: the map in its own box
        FrameLayout mapBox = new FrameLayout(this);
        mapBox.addView(buildMapCard(), new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout speed = new LinearLayout(this);
        speed.setOrientation(LinearLayout.VERTICAL);
        speed.setGravity(Gravity.CENTER);
        speed.setBackground(UiKit.frostOval(d));
        speedVal = text(lastSpeedKmh >= 0 ? String.valueOf(lastSpeedKmh) : "--", 20, 0xFF111827, true);
        speedVal.setGravity(Gravity.CENTER);
        TextView speedUnit = text("km/h", 9, 0xFF6B7280, false);
        speedUnit.setGravity(Gravity.CENTER);
        speed.addView(speedVal, new LinearLayout.LayoutParams(WRAP, WRAP));
        speed.addView(speedUnit, new LinearLayout.LayoutParams(WRAP, WRAP));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(dp(68), dp(68), Gravity.TOP | Gravity.START);
        slp.setMargins(dp(14), dp(14), 0, 0);
        mapBox.addView(speed, slp);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.VERTICAL);
        btns.addView(mapButton(UiKit.LAYERS, () -> toggleMapPanel()), mapBtnLp(true));
        if (mapActive) {
            btns.addView(mapButton(UiKit.LOCATE, () -> recenterMap()), mapBtnLp(true));
        }
        btns.addView(mapButton(UiKit.NAV, () -> openFirst(MAPS_PKGS, new String[]{"map", "navi", "gps"},
                "No navigation app found")), mapBtnLp(false));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.END);
        blp.setMargins(0, 0, dp(14), dp(14));
        mapBox.addView(btns, blp);

        mapPanel = buildMapPanel();
        FrameLayout.LayoutParams mpl = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM);
        mpl.setMargins(dp(14), 0, dp(14 + 50 + 12), dp(14));
        mapBox.addView(mapPanel, mpl);

        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(0, MATCH, 1.7f);
        ml.rightMargin = dp(12);
        page.addView(mapBox, ml);

        // right: navigation + assistant, music, updates
        widgetCol = new LinearLayout(this);
        widgetCol.setOrientation(LinearLayout.VERTICAL);
        widgetCol.addView(buildNavCard(), new LinearLayout.LayoutParams(MATCH, WRAP));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        mlp.topMargin = dp(12);
        widgetCol.addView(buildMusicCard(), mlp);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(MATCH, WRAP);
        ulp.topMargin = dp(12);
        widgetCol.addView(buildUpdateCard(), ulp);
        page.addView(widgetCol, new LinearLayout.LayoutParams(0, MATCH, 1f));
        return page;
    }

    private UiKit.GlyphButton mapButton(int kind, Runnable action) {
        UiKit.GlyphButton b = new UiKit.GlyphButton(this, kind);
        b.setColor(0xFF1F2937);
        b.setBackground(UiKit.frostOval(d));
        b.setClickable(true);
        addPressEffect(b);
        b.setOnClickListener(vw -> action.run());
        return b;
    }

    private LinearLayout.LayoutParams mapBtnLp(boolean gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(50), dp(50));
        if (gap) {
            lp.bottomMargin = dp(10);
        }
        return lp;
    }

    private View buildMapCard() {
        FrameLayout card = new FrameLayout(this);
        if (showMap && ensureMapView()) {
            mapActive = true;
            mapCard = card;
            card.setBackground(UiKit.glass(dp(24), d));
            card.setPadding(dp(2), dp(2), dp(2), dp(2));
            card.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(24));
                }
            });
            card.setClipToOutline(true);
            card.addView(mapView, new FrameLayout.LayoutParams(MATCH, MATCH));

            mapMsg = text("", 14, Color.WHITE, true);
            mapMsg.setGravity(Gravity.CENTER);
            mapMsg.setVisibility(View.GONE);
            mapMsg.setBackground(UiKit.dark(dp(14), d));
            mapMsg.setPadding(dp(14), dp(8), dp(14), dp(8));
            card.addView(mapMsg, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
            return card;
        }
        // Fallback: a plain "Maps" shortcut card (map turned off, or WebView missing on this device)
        mapMsg = null;
        UiKit.FeatureCard fc = new UiKit.FeatureCard(this, UiKit.PIN, 0xFF1E40AF, d);
        fc.setBackground(UiKit.gradient(0xFF1E40AF, 0xFF0891B2, dp(24), d));
        fc.setClickable(true);
        addPressEffect(fc);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text("Maps", 20, Color.WHITE, true));
        col.addView(text("Open navigation", 13, 0xDDFFFFFF, false));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM | Gravity.START);
        lp.setMargins(dp(18), 0, dp(18), dp(16));
        fc.addView(col, lp);
        fc.setOnClickListener(vw -> openFirst(MAPS_PKGS, new String[]{"map", "navi", "gps"},
                "No navigation app found"));
        return fc;
    }

    private boolean ensureMapView() {
        if (mapView != null) {
            return true;
        }
        try {
            WebView w = new WebView(this);
            WebSettings s = w.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setGeolocationEnabled(true);
            s.setUserAgentString(MAP_UA);
            w.setBackgroundColor(0xFF111827);
            w.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    if (mapMsg != null) {
                        mapMsg.setVisibility(View.GONE);
                    }
                    if (mapMode == MODE_NAV) {
                        pushRoute();
                    }
                }

                @Override
                public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                    if (mapMsg != null) {
                        mapMsg.setText("The map needs an internet connection");
                        mapMsg.setVisibility(View.VISIBLE);
                    }
                }
            });
            w.setWebChromeClient(new WebChromeClient() {
                @Override
                public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                    cb.invoke(origin, true, false);
                }
            });
            mapView = w;
            loadMap(false);
            return true;
        } catch (Throwable t) {
            mapView = null;
            return false;
        }
    }

    private void loadMap(boolean force) {
        if (mapView == null) {
            return;
        }
        int want = (nav != null || mapSource == 1) ? MODE_NAV : MODE_GOOGLE;
        if (!force && mapView.getUrl() != null && want == mapMode) {
            return;
        }
        mapMode = want;
        Location loc = lastFix != null ? lastFix : lastLocation();
        if (want == MODE_NAV) {
            double la = loc != null ? loc.getLatitude() : 30.0;
            double lo = loc != null ? loc.getLongitude() : 70.0;
            mapView.loadDataWithBaseURL("https://launcher.local/", navMapHtml(la, lo, loc != null),
                    "text/html", "utf-8", null);
            return;
        }
        String[] basemaps = {"roadmap", "satellite", "terrain"};
        StringBuilder u = new StringBuilder("https://www.google.com/maps/@?api=1&map_action=map");
        if (loc != null) {
            u.append(String.format(Locale.US, "&center=%.6f,%.6f&zoom=16", loc.getLatitude(), loc.getLongitude()));
        }
        u.append("&basemap=").append(basemaps[Math.max(0, Math.min(2, mapType))]);
        u.append("&layer=").append(mapTraffic ? "traffic" : "none");
        mapView.loadUrl(u.toString());
    }

    private void recenterMap() {
        if (mapMode == MODE_NAV && mapView != null) {
            Location l = lastFix != null ? lastFix : lastLocation();
            if (l != null) {
                mapView.evaluateJavascript(String.format(Locale.US, "recenter(%.6f,%.6f)",
                        l.getLatitude(), l.getLongitude()), null);
                return;
            }
        }
        loadMap(true);
    }

    /** A small Leaflet page: dark OpenStreetMap tiles, your position and the route line. */
    private String navMapHtml(double la, double lo, boolean fix) {
        String pos = String.format(Locale.US, "%.6f,%.6f", la, lo);
        return "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1'>"
                + "<link rel='stylesheet' href='https://unpkg.com/leaflet@1.9.4/dist/leaflet.css'>"
                + "<style>html,body,#map{height:100%;margin:0;background:#111827}"
                + ".dark .leaflet-tile-pane{filter:invert(1) hue-rotate(180deg) brightness(.95) contrast(.9)}"
                + ".me{width:20px;height:20px;border-radius:50%;background:#3b82f6;border:3px solid #fff;"
                + "box-shadow:0 0 0 7px rgba(59,130,246,.30)}"
                + ".leaflet-control-attribution{font-size:9px}</style></head>"
                + "<body class='dark'><div id='map'></div>"
                + "<script src='https://unpkg.com/leaflet@1.9.4/dist/leaflet.js'></script><script>"
                + "var map=L.map('map',{zoomControl:false}).setView([" + pos + "]," + (fix ? 16 : 5) + ");"
                + "L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',"
                + "{maxZoom:19,attribution:'&copy; OpenStreetMap contributors'}).addTo(map);"
                + "var me=L.marker([" + pos + "],{icon:L.divIcon({className:'',"
                + "html:'<div class=\"me\"></div>',iconSize:[20,20]})}).addTo(map);"
                + "var line=null,dest=null,follow=true;"
                + "map.on('dragstart',function(){follow=false;});"
                + "function setPos(a,b){me.setLatLng([a,b]);if(follow){map.setView([a,b],map.getZoom(),{animate:false});}}"
                + "function setRoute(pts,a,b){if(line){map.removeLayer(line);}if(dest){map.removeLayer(dest);}"
                + "line=L.polyline(pts,{color:'#4da3ff',weight:8,opacity:.95}).addTo(map);"
                + "dest=L.circleMarker([a,b],{radius:9,color:'#fff',weight:3,fillColor:'#ef4444',fillOpacity:1}).addTo(map);"
                + "follow=false;map.fitBounds(line.getBounds(),{padding:[50,50]});"
                + "setTimeout(function(){follow=true;},3000);}"
                + "function clearRoute(){if(line){map.removeLayer(line);line=null;}"
                + "if(dest){map.removeLayer(dest);dest=null;}}"
                + "function recenter(a,b){follow=true;map.setView([a,b],17);}"
                + "</script></body></html>";
    }

    private void pushRoute() {
        if (nav == null || mapView == null || mapMode != MODE_NAV) {
            return;
        }
        Navigator.Route r = nav.route();
        int n = r.lat.length;
        int stride = Math.max(1, n / 800);
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < n; i += stride) {
            if (sb.length() > 1) {
                sb.append(',');
            }
            sb.append(String.format(Locale.US, "[%.5f,%.5f]", r.lat[i], r.lon[i]));
        }
        sb.append(String.format(Locale.US, ",[%.5f,%.5f]]", r.lat[n - 1], r.lon[n - 1]));
        mapView.evaluateJavascript("setRoute(" + sb + ","
                + String.format(Locale.US, "%.6f,%.6f", r.destLat, r.destLon) + ")", null);
    }

    private Location lastLocation() {
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) {
                return null;
            }
            Location best = null;
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) {
                    best = l;
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    private void requestLocationIfNeeded() {
        if (askedLocation || Build.VERSION.SDK_INT < 23) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            askedLocation = true;
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 7);
        }
    }

    private void onLocation(Location l) {
        lastFix = l;
        updateSpeed(l);
        if (mapMode == MODE_NAV && mapView != null) {
            mapView.evaluateJavascript(String.format(Locale.US, "setPos(%.6f,%.6f)",
                    l.getLatitude(), l.getLongitude()), null);
        }
        if (nav != null) {
            guide(l);
        }
    }

    private void guide(Location l) {
        Navigator nv = nav;
        if (nv == null) {
            return;
        }
        Navigator.Guidance g = nv.update(l.getLatitude(), l.getLongitude());
        String title = g.arrived ? "Arrived" : Navigator.formatDistance(g.toManeuver);
        int mins = (int) Math.max(1, Math.round(g.remainingSec / 60.0));
        Calendar eta = Calendar.getInstance();
        eta.add(Calendar.SECOND, (int) g.remainingSec);
        String etaText = new SimpleDateFormat(clock24 ? "HH:mm" : "h:mm a", Locale.US).format(eta.getTime());
        String sub = Navigator.formatDistance(g.remaining) + "  \u00b7  " + mins + " min  \u00b7  ETA " + etaText;
        Bitmap icon = UiKit.maneuverBitmap(g.type, g.modifier, dp(40), Color.WHITE);
        NavState.set(title, g.instruction, g.arrived ? "" : sub, icon);
        if (g.speak != null) {
            speak(g.speak);
        }
        if (g.arrived) {
            if (!arrivalScheduled) {
                arrivalScheduled = true;
                ui.postDelayed(() -> stopNavigation(), 8000);
            }
        } else if (g.offRoute) {
            reroute(l);
        }
    }

    private void reroute(Location l) {
        long now = System.currentTimeMillis();
        if (nav == null || now - lastRerouteMs < 15000) {
            return;
        }
        lastRerouteMs = now;
        final double dla = nav.route().destLat;
        final double dlo = nav.route().destLon;
        final double fla = l.getLatitude();
        final double flo = l.getLongitude();
        speak("Rerouting");
        new Thread(() -> {
            try {
                final Navigator.Route r = Geo.route(fla, flo, dla, dlo);
                ui.post(() -> {
                    if (nav != null) {
                        nav = new Navigator(r);
                        pushRoute();
                    }
                });
            } catch (Throwable ignored) {
                // keep the old route and try again later
            }
        }).start();
    }

    private void startLocation() {
        if (locUpdates) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= 23
                    && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm != null) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, locListener);
                locUpdates = true;
            }
        } catch (Throwable ignored) {
            // no GPS provider on this device
        }
    }

    private void stopLocation() {
        if (!locUpdates) {
            return;
        }
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm != null) {
                lm.removeUpdates(locListener);
            }
        } catch (Throwable ignored) {
            // ignore
        }
        locUpdates = false;
    }

    private void updateSpeed(Location l) {
        if (l != null && l.hasSpeed()) {
            lastSpeedKmh = Math.round(l.getSpeed() * 3.6f);
        } else {
            lastSpeedKmh = -1;
        }
        if (speedVal != null) {
            speedVal.setText(lastSpeedKmh >= 0 ? String.valueOf(lastSpeedKmh) : "--");
        }
    }

    /** Top-right box: turn-by-turn from Google Maps (or a Navigate shortcut) plus the Assistant button. */
    private View buildNavCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(UiKit.frost(dp(26), d));

        FrameLayout area = new FrameLayout(this);

        navIdle = shortcutTile(UiKit.tile(UiKit.NAV, dp(56), 0xFF1D4ED8, 0xFF38BDF8), "Navigate", () ->
                openFirst(MAPS_PKGS, new String[]{"map", "navi", "gps"}, "No navigation app found"));
        area.addView(navIdle, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER));

        navBanner = new LinearLayout(this);
        navBanner.setOrientation(LinearLayout.HORIZONTAL);
        navBanner.setGravity(Gravity.CENTER_VERTICAL);
        navBanner.setClickable(true);
        addPressEffect(navBanner);
        navBanner.setOnClickListener(vw -> {
            if (!NavState.internalActive) {
                openFirst(MAPS_PKGS, new String[]{"map", "navi", "gps"}, "No navigation app found");
            }
        });
        navBanner.setVisibility(View.GONE);
        navIcon = new ImageView(this);
        navIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        navIcon.setPadding(dp(8), dp(8), dp(8), dp(8));
        navIcon.setBackground(UiKit.gradient(0xFF2563EB, 0xFF38BDF8, dp(14), d));
        navBanner.addView(navIcon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        navTitle = text("", 22, 0xFF111827, true);
        navTitle.setSingleLine(true);
        navTitle.setEllipsize(TextUtils.TruncateAt.END);
        navText = text("", 14, 0xFF374151, false);
        navText.setSingleLine(true);
        navText.setEllipsize(TextUtils.TruncateAt.END);
        navSub = text("", 12, 0xFF6B7280, false);
        navSub.setSingleLine(true);
        navSub.setEllipsize(TextUtils.TruncateAt.END);
        tcol.addView(navTitle);
        tcol.addView(navText);
        tcol.addView(navSub);
        LinearLayout.LayoutParams tcl = new LinearLayout.LayoutParams(0, WRAP, 1f);
        tcl.leftMargin = dp(12);
        navBanner.addView(tcol, tcl);
        navEnd = actionPill("End", 0xFFDC2626);
        navEnd.setVisibility(View.GONE);
        navEnd.setOnClickListener(vw -> {
            stopNavigation();
            toast("Navigation ended");
        });
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(WRAP, WRAP);
        el.leftMargin = dp(8);
        navBanner.addView(navEnd, el);
        area.addView(navBanner, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_VERTICAL));
        card.addView(area, new LinearLayout.LayoutParams(0, WRAP, 1.7f));

        View div = new View(this);
        div.setBackgroundColor(0x33000000);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(64));
        dl.leftMargin = dp(8);
        dl.rightMargin = dp(8);
        card.addView(div, dl);

        card.addView(shortcutTile(UiKit.tile(UiKit.SPARK, dp(56), 0xFF6366F1, 0xFF22D3EE), "Assistant",
                () -> startAssistant()), new LinearLayout.LayoutParams(0, WRAP, 1f));
        return card;
    }

    // ------------------------------------------------------------ map panel

    private void toggleMapPanel() {
        if (mapPanel == null) {
            return;
        }
        boolean show = mapPanel.getVisibility() != View.VISIBLE;
        mapPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) {
            hideKeyboard();
        }
    }

    private void hideKeyboard() {
        try {
            InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null && destField != null) {
                im.hideSoftInputFromWindow(destField.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {
            // ignore
        }
    }

    private TextView actionPill(String label, int bgColor) {
        TextView t = text(label, 15, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(18), dp(10), dp(18), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(bgColor);
        t.setBackground(bg);
        t.setClickable(true);
        addPressEffect(t);
        return t;
    }

    private void styleSeg(List<TextView> items, int sel) {
        for (int i = 0; i < items.size(); i++) {
            TextView t = items.get(i);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(12));
            bg.setColor(i == sel ? 0xFF2563EB : 0x1A000000);
            t.setBackground(bg);
            t.setTextColor(i == sel ? Color.WHITE : 0xFF111827);
        }
    }

    private View lightSegmented(String[] labels, int sel, IntCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final List<TextView> items = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = text(labels[i], 14, 0xFF111827, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(8), dp(10), dp(8), dp(10));
            t.setClickable(true);
            items.add(t);
            t.setOnClickListener(vw -> {
                styleSeg(items, idx);
                cb.run(idx);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
            if (i < labels.length - 1) {
                lp.rightMargin = dp(8);
            }
            row.addView(t, lp);
        }
        styleSeg(items, sel);
        return row;
    }

    /** CarPlay-style map settings: destination, map type, traffic. */
    private View buildMapPanel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(14), dp(12), dp(14), dp(12));
        p.setBackground(UiKit.frost(dp(22), d));
        p.setClickable(true);
        p.setVisibility(View.GONE);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        destField = new EditText(this);
        destField.setHint("Where to?");
        destField.setHintTextColor(0xFF6B7280);
        destField.setTextColor(0xFF111827);
        destField.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(16));
        destField.setSingleLine(true);
        destField.setImeOptions(EditorInfo.IME_ACTION_GO);
        destField.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable fb = new GradientDrawable();
        fb.setColor(0x22000000);
        fb.setCornerRadius(dp(14));
        destField.setBackground(fb);
        destField.setOnEditorActionListener((tv, actionId, ev) -> {
            startInternalNavigation();
            return true;
        });
        row.addView(destField, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView route = actionPill("Maps app", 0xFF2563EB);
        route.setOnClickListener(vw -> openMapsAppNavigation());
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(WRAP, WRAP);
        rl.leftMargin = dp(8);
        row.addView(route, rl);
        TextView go = actionPill("Start", 0xFF16A34A);
        go.setOnClickListener(vw -> startInternalNavigation());
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(WRAP, WRAP);
        gl.leftMargin = dp(8);
        row.addView(go, gl);
        p.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        TextView hint = text("Start: live turn-by-turn on this screen.  Maps app: opens Google Maps.", 11, 0xFF6B7280, false);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(WRAP, WRAP);
        hl.topMargin = dp(6);
        p.addView(hint, hl);

        if (mapActive) {
            TextView mt = text("Map type", 12, 0xFF6B7280, true);
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(WRAP, WRAP);
            ml.topMargin = dp(10);
            p.addView(mt, ml);
            p.addView(lightSegmented(new String[]{"Map", "Satellite", "Terrain"}, mapType, v -> {
                mapType = v;
                putInt("mapType", v);
                loadMap(true);
            }), new LinearLayout.LayoutParams(MATCH, WRAP));

            LinearLayout tr = new LinearLayout(this);
            tr.setOrientation(LinearLayout.HORIZONTAL);
            tr.setGravity(Gravity.CENTER_VERTICAL);
            tr.addView(text("Traffic", 15, 0xFF111827, true), new LinearLayout.LayoutParams(0, WRAP, 1f));
            Switch sw = new Switch(this);
            sw.setChecked(mapTraffic);
            sw.setOnCheckedChangeListener((btn, checked) -> {
                mapTraffic = checked;
                putBool("mapTraffic", checked);
                loadMap(true);
            });
            tr.addView(sw, new LinearLayout.LayoutParams(WRAP, WRAP));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(MATCH, WRAP);
            tl.topMargin = dp(10);
            p.addView(tr, tl);
        }
        return p;
    }

    /** Search the destination, build a route and start live guidance on the dashboard. */
    private void startInternalNavigation() {
        final String q = destField == null ? "" : destField.getText().toString().trim();
        if (q.length() == 0) {
            toast("Type a destination first");
            return;
        }
        hideKeyboard();
        final Location cur = lastFix != null ? lastFix : lastLocation();
        if (cur == null) {
            toast("Waiting for a GPS fix. Try again in a moment.");
            return;
        }
        toast("Searching...");
        new Thread(() -> {
            try {
                final List<Geo.Place> res = Geo.geocode(q, cur.getLatitude(), cur.getLongitude());
                ui.post(() -> choosePlace(res, cur));
            } catch (Throwable t) {
                ui.post(() -> toast("Search failed. Check the internet connection."));
            }
        }).start();
    }

    private void choosePlace(final List<Geo.Place> res, final Location cur) {
        if (res.isEmpty()) {
            toast("Place not found. Try a more specific name.");
            return;
        }
        if (res.size() == 1) {
            beginNavigation(res.get(0), cur);
            return;
        }
        String[] names = new String[res.size()];
        for (int i = 0; i < names.length; i++) {
            String n = res.get(i).name;
            names[i] = n.length() > 80 ? n.substring(0, 80) + "..." : n;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Choose destination")
                .setItems(names, (dlg, which) -> beginNavigation(res.get(which), cur))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void beginNavigation(final Geo.Place p, final Location cur) {
        toast("Finding route...");
        initTts();
        new Thread(() -> {
            try {
                final Navigator.Route r = Geo.route(cur.getLatitude(), cur.getLongitude(), p.lat, p.lon);
                ui.post(() -> {
                    nav = new Navigator(r);
                    NavState.internalActive = true;
                    lastRerouteMs = System.currentTimeMillis();
                    arrivalScheduled = false;
                    if (mapPanel != null) {
                        mapPanel.setVisibility(View.GONE);
                    }
                    loadMap(true);
                    speak("Starting navigation");
                    guide(cur);
                });
            } catch (Throwable t) {
                ui.post(() -> toast("Could not find a route"));
            }
        }).start();
    }

    private void stopNavigation() {
        nav = null;
        arrivalScheduled = false;
        NavState.internalActive = false;
        NavState.clear();
        try {
            if (tts != null) {
                tts.stop();
            }
        } catch (Throwable ignored) {
            // ignore
        }
        if (mapView != null && mapMode == MODE_NAV) {
            if (mapSource == 1) {
                mapView.evaluateJavascript("clearRoute()", null);
            } else {
                loadMap(true);
            }
        }
    }

    private void initTts() {
        if (tts != null) {
            return;
        }
        try {
            tts = new TextToSpeech(this, status -> {
                ttsReady = status == TextToSpeech.SUCCESS;
                if (ttsReady && pendingSpeech != null) {
                    String s = pendingSpeech;
                    pendingSpeech = null;
                    speak(s);
                }
            });
        } catch (Throwable t) {
            tts = null;
        }
    }

    private void speak(String s) {
        if (!voiceOn) {
            return;
        }
        if (tts == null) {
            initTts();
        }
        if (!ttsReady) {
            pendingSpeech = s;
            return;
        }
        try {
            tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "nav");
        } catch (Throwable ignored) {
            // no speech engine
        }
    }

    /** Hands the trip to the Google Maps app (its turn-by-turn then also shows in the navigation box). */
    private void openMapsAppNavigation() {
        String q = destField == null ? "" : destField.getText().toString().trim();
        if (q.length() == 0) {
            toast("Type a destination first");
            return;
        }
        hideKeyboard();
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(q) + "&mode=d"));
            i.setPackage("com.google.android.apps.maps");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            mapPanel.setVisibility(View.GONE);
            return;
        } catch (Throwable ignored) {
            // Google Maps app not installed, try any navigation app
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q)));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            mapPanel.setVisibility(View.GONE);
        } catch (Throwable t) {
            toast("No navigation app found");
        }
    }

    private View shortcutTile(Bitmap icon, String label, Runnable action) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(dp(4), dp(4), dp(4), dp(4));
        t.setClickable(true);
        addPressEffect(t);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(icon);
        t.addView(iv, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView tv = text(label, 13, 0xFF1F2937, true);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.topMargin = dp(6);
        t.addView(tv, lp);
        t.setOnClickListener(vw -> action.run());
        return t;
    }

    private void startAssistant() {
        try {
            Intent i = new Intent(Intent.ACTION_VOICE_COMMAND);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        } catch (Throwable ignored) {
            // no voice command handler, try the apps directly
        }
        openFirst(new String[]{"com.google.android.apps.bard", "com.google.android.googlequicksearchbox"},
                new String[]{"assistant", "gemini", "voice"}, "No assistant app found");
    }

    private View buildMusicCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(10));
        card.setBackground(UiKit.frost(dp(26), d));
        card.setClickable(true);
        addPressEffect(card);
        card.setOnClickListener(vw -> {
            if (!notifAccessEnabled()) {
                openNotificationAccess();
            } else {
                openFirst(MUSIC_PKGS, new String[]{"music", "player", "media"}, "No music app found");
            }
        });

        musicArt = new ImageView(this);
        musicArt.setScaleType(ImageView.ScaleType.FIT_CENTER);
        card.addView(musicArt, new LinearLayout.LayoutParams(dp(64), dp(64)));

        musicTitle = text("Not Playing", 18, 0xFF111827, true);
        musicTitle.setSingleLine(true);
        musicTitle.setEllipsize(TextUtils.TruncateAt.END);
        musicTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(MATCH, WRAP);
        tl.topMargin = dp(8);
        card.addView(musicTitle, tl);
        musicArtist = text("", 13, 0xFF4B5563, false);
        musicArtist.setSingleLine(true);
        musicArtist.setEllipsize(TextUtils.TruncateAt.END);
        musicArtist.setGravity(Gravity.CENTER);
        card.addView(musicArtist, new LinearLayout.LayoutParams(MATCH, WRAP));
        musicApp = text("", 11, 0xFF6B7280, false);
        musicApp.setSingleLine(true);
        musicApp.setEllipsize(TextUtils.TruncateAt.END);
        musicApp.setGravity(Gravity.CENTER);
        card.addView(musicApp, new LinearLayout.LayoutParams(MATCH, WRAP));

        card.addView(new View(this), new LinearLayout.LayoutParams(MATCH, 0, 1f));

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        UiKit.GlyphButton prev = controlButton(UiKit.PREV, 46);
        prev.setOnClickListener(vw -> {
            if (mc != null) {
                mc.getTransportControls().skipToPrevious();
            }
        });
        playBtn = controlButton(UiKit.PLAY, 56);
        playBtn.setOnClickListener(vw -> {
            if (mc == null) {
                openFirst(MUSIC_PKGS, new String[]{"music", "player", "media"}, "No music app found");
                return;
            }
            PlaybackState ps = mc.getPlaybackState();
            if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
                mc.getTransportControls().pause();
            } else {
                mc.getTransportControls().play();
            }
        });
        UiKit.GlyphButton next = controlButton(UiKit.NEXT, 46);
        next.setOnClickListener(vw -> {
            if (mc != null) {
                mc.getTransportControls().skipToNext();
            }
        });
        controls.addView(prev, controlLp(46));
        controls.addView(playBtn, controlLp(56));
        controls.addView(next, controlLp(46));
        card.addView(controls, new LinearLayout.LayoutParams(MATCH, WRAP));
        return card;
    }

    private UiKit.GlyphButton controlButton(int kind, int sizeDp) {
        UiKit.GlyphButton b = new UiKit.GlyphButton(this, kind);
        b.setColor(0xFF1F2937);
        b.setClickable(true);
        addPressEffect(b);
        return b;
    }

    private LinearLayout.LayoutParams controlLp(int sizeDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp));
        lp.leftMargin = dp(6);
        lp.rightMargin = dp(6);
        return lp;
    }

    private View buildUpdateCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(10), dp(14), dp(10));
        card.setBackground(UiKit.frost(dp(22), d));
        card.setClickable(true);
        addPressEffect(card);

        UiKit.GlyphButton icon = new UiKit.GlyphButton(this, UiKit.REFRESH);
        icon.setColor(0xFF047857);
        card.addView(icon, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text("Updates", 14, 0xFF111827, true));
        updateStatus = text(statusText, 12, 0xFF374151, false);
        updateStatus.setSingleLine(true);
        updateStatus.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(updateStatus);
        updateInfo = text("", 10, 0xFF6B7280, false);
        updateInfo.setSingleLine(true);
        col.addView(updateInfo);
        refreshUpdateInfo();
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, WRAP, 1f);
        cl.leftMargin = dp(10);
        card.addView(col, cl);

        card.setOnClickListener(vw -> {
            if (pending != null) {
                showUpdateDialog(pending);
            } else {
                checkForUpdates(true);
            }
        });
        card.setOnLongClickListener(vw -> {
            boolean on = !prefs.getBoolean("autoCheck", true);
            putBool("autoCheck", on);
            refreshUpdateInfo();
            toast("Automatic update check " + (on ? "on" : "off"));
            return true;
        });
        return card;
    }

    // ------------------------------------------------------- clock + calendar

    private View buildClockPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.HORIZONTAL);
        page.setGravity(Gravity.CENTER_VERTICAL);
        page.setPadding(dp(24), dp(12), dp(24), dp(30));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER);
        String fmt = clock24 ? "HH:mm" : "h:mm";
        TextClock big = new TextClock(this);
        big.setFormat12Hour(fmt);
        big.setFormat24Hour(fmt);
        big.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(88));
        big.setTextColor(0xFFCDE8FF);
        big.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        big.setGravity(Gravity.CENTER);
        left.addView(big, new LinearLayout.LayoutParams(WRAP, WRAP));
        TextClock day = new TextClock(this);
        day.setFormat12Hour("EEEE, d MMMM");
        day.setFormat24Hour("EEEE, d MMMM");
        day.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(18));
        day.setTextColor(0xFF9AA4C0);
        day.setGravity(Gravity.CENTER);
        left.addView(day, new LinearLayout.LayoutParams(WRAP, WRAP));
        page.addView(left, new LinearLayout.LayoutParams(0, MATCH, 1f));

        page.addView(buildCalendar(), new LinearLayout.LayoutParams(0, MATCH, 1f));
        return page;
    }

    private String hijriDate() {
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                android.icu.text.SimpleDateFormat f = new android.icu.text.SimpleDateFormat(
                        "d MMMM", new android.icu.util.ULocale("en@calendar=islamic-civil"));
                return f.format(new java.util.Date());
            } catch (Throwable ignored) {
                // ICU not available
            }
        }
        return "";
    }

    private View buildCalendar() {
        Calendar cal = Calendar.getInstance();
        final int today = cal.get(Calendar.DAY_OF_MONTH);
        calDay = today;
        cal.set(Calendar.DAY_OF_MONTH, 1);
        int first = cal.get(Calendar.DAY_OF_WEEK) - 1;
        int days = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        String month = new SimpleDateFormat("MMM", Locale.US).format(cal.getTime()).toUpperCase(Locale.US);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(16), 0, dp(16), 0);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text(month, 18, 0xFFEF4444, true));
        String h = hijriDate();
        if (h.length() > 0) {
            TextView ht = text(h, 16, 0xFF9AA4C0, false);
            ht.setPadding(dp(10), 0, 0, 0);
            head.addView(ht);
        }
        box.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        String[] wd = {"S", "M", "T", "W", "T", "F", "S"};
        LinearLayout wrow = new LinearLayout(this);
        wrow.setOrientation(LinearLayout.HORIZONTAL);
        for (String w : wd) {
            TextView t = text(w, 14, 0xFF9AA4C0, true);
            t.setGravity(Gravity.CENTER);
            wrow.addView(t, new LinearLayout.LayoutParams(0, dp(34), 1f));
        }
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        wlp.topMargin = dp(10);
        box.addView(wrow, wlp);

        int rows = (first + days + 6) / 7;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 7; c++) {
                int num = r * 7 + c - first + 1;
                TextView t = text(num >= 1 && num <= days ? String.valueOf(num) : "", 16, Color.WHITE, false);
                t.setGravity(Gravity.CENTER);
                if (num == today) {
                    GradientDrawable circle = new GradientDrawable();
                    circle.setShape(GradientDrawable.OVAL);
                    circle.setColor(0xFFEF4444);
                    t.setBackground(circle);
                    t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                }
                row.addView(t, new LinearLayout.LayoutParams(0, dp(40), 1f));
            }
            box.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        return box;
    }

    private void addPressEffect(View target) {
        target.setOnTouchListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
            }
            return false;
        });
    }

    // ------------------------------------------------------------ app pages

    /** CarPlay-style home screens: exactly 8 big icons per page (2 rows x 4 columns), centred. */
    private void rebuildAppPages() {
        if (pager == null || pager.getWidth() <= 0 || pager.getHeight() <= 0) {
            return;
        }
        if (pager.getChildCount() > appStart()) {
            pager.removeViews(appStart(), pager.getChildCount() - appStart());
        }
        final int cols = 4;
        final int rows = 2;
        final int per = cols * rows;
        int availW = pager.getWidth() - dp(40);
        int availH = pager.getHeight() - dp(12) - dp(34);
        int cellW = availW / cols;
        int cellH = availH / rows;
        int labelH = (int) (sp(14) * d * 1.5f);
        int iconPx = Math.min(dp(iconDp), Math.min((int) (cellW * 0.72f), cellH - labelH - dp(22)));
        iconPx = Math.max(dp(32), iconPx);
        int n = Math.max(1, (apps.size() + per - 1) / per);
        for (int p = 0; p < n; p++) {
            pager.addView(buildAppPage(p * per, Math.min(apps.size(), (p + 1) * per),
                    cols, rows, cellW, cellH, iconPx), new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        appPageCount = n;
        dots.setCount(pager.getChildCount());
        pager.setPage(currentPage, false);
        dots.setSelectedPage(pager.getPage());
    }

    private View buildAppPage(int from, int to, int cols, int rows, int cellW, int cellH, int iconPx) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setPadding(dp(10), dp(12), dp(10), dp(34));
        int idx = from;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            for (int c = 0; c < cols; c++) {
                if (idx < to) {
                    row.addView(makeCell(apps.get(idx), iconPx), new LinearLayout.LayoutParams(cellW, cellH));
                } else {
                    row.addView(new View(this), new LinearLayout.LayoutParams(cellW, cellH));
                }
                idx++;
            }
            page.addView(row, new LinearLayout.LayoutParams(cellW * cols, cellH));
        }
        return page;
    }

    private View makeCell(final AppItem it, int iconPx) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(4), dp(4), dp(4), dp(4));
        cell.setBackground(pressedBg());
        cell.setClickable(true);

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(it.icon);
        cell.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));

        TextView tv = new TextView(this);
        tv.setText(it.label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(14));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        tlp.topMargin = dp(8);
        cell.addView(tv, tlp);

        cell.setOnClickListener(vw -> launch(it));
        cell.setOnLongClickListener(vw -> {
            toggleDock(it);
            return true;
        });
        return cell;
    }

    private Drawable pressedBg() {
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(0x33FFFFFF);
        pressed.setCornerRadius(dp(16));
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_pressed}, pressed);
        sl.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return sl;
    }

    // --------------------------------------------------------------- widgets

    private List<Integer> getWidgetIds() {
        List<Integer> out = new ArrayList<>();
        String v = prefs.getString("widgetIds", "");
        if (v != null && v.length() > 0) {
            for (String x : v.split(",")) {
                try {
                    out.add(Integer.parseInt(x));
                } catch (NumberFormatException ignored) {
                    // skip
                }
            }
        }
        return out;
    }

    private void saveWidgetIds(List<Integer> ids) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(ids.get(i));
        }
        prefs.edit().putString("widgetIds", sb.toString()).apply();
    }

    private void addWidgetId(int id) {
        List<Integer> ids = getWidgetIds();
        if (!ids.contains(id)) {
            ids.add(id);
        }
        saveWidgetIds(ids);
        refreshWidgetsPage();
        toast("Widget added");
    }

    private void removeWidgetId(int id) {
        List<Integer> ids = getWidgetIds();
        ids.remove(Integer.valueOf(id));
        saveWidgetIds(ids);
        try {
            if (widgetHost != null) {
                widgetHost.deleteAppWidgetId(id);
            }
        } catch (Throwable ignored) {
            // ignore
        }
        refreshWidgetsPage();
    }

    private void refreshWidgetsPage() {
        if (pager == null || !showWidgets || pager.getChildCount() < 3) {
            return;
        }
        pager.removeViewAt(2);
        pager.addView(buildWidgetsPage(), 2, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private View buildWidgetsPage() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(14), dp(18), dp(44));
        col.addView(text("Widgets", 20, Color.WHITE, true), new LinearLayout.LayoutParams(WRAP, WRAP));

        List<View> boxes = new ArrayList<>();
        for (int id : getWidgetIds()) {
            View b = widgetBox(id);
            if (b != null) {
                boxes.add(b);
            }
        }
        boxes.add(addWidgetBox());

        LinearLayout row = null;
        int inRow = 0;
        for (View b : boxes) {
            if (row == null || inRow == 2) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(MATCH, WRAP);
                rl.topMargin = dp(10);
                col.addView(row, rl);
                inRow = 0;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(220), 1f);
            lp.leftMargin = dp(6);
            lp.rightMargin = dp(6);
            row.addView(b, lp);
            inRow++;
        }
        if (row != null && inRow == 1) {
            row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(220), 1f));
        }
        sv.addView(col, new ViewGroup.LayoutParams(MATCH, WRAP));
        return sv;
    }

    private View addWidgetBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(UiKit.frost(dp(22), d));
        box.setClickable(true);
        addPressEffect(box);
        UiKit.GlyphButton plus = new UiKit.GlyphButton(this, UiKit.PLUS);
        plus.setColor(0xFF1F2937);
        box.addView(plus, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView t = text("Add widget", 15, 0xFF1F2937, true);
        t.setGravity(Gravity.CENTER);
        box.addView(t, new LinearLayout.LayoutParams(WRAP, WRAP));
        box.setOnClickListener(vw -> pickWidget());
        return box;
    }

    private View widgetBox(final int id) {
        if (widgetHost == null || widgetMgr == null) {
            return null;
        }
        try {
            AppWidgetProviderInfo info = widgetMgr.getAppWidgetInfo(id);
            if (info == null) {
                return null;
            }
            AppWidgetHostView hv = widgetHost.createView(getApplicationContext(), id, info);
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int wdp = (int) (Math.max(dm.widthPixels, dm.heightPixels) / d / 2f) - 60;
            try {
                hv.updateAppWidgetSize(null, wdp, 200, wdp, 200);
            } catch (Throwable ignored) {
                // optional
            }
            FrameLayout box = new FrameLayout(this);
            box.setBackground(UiKit.frost(dp(22), d));
            box.setPadding(dp(8), dp(8), dp(8), dp(8));
            box.addView(hv, new FrameLayout.LayoutParams(MATCH, MATCH));
            TextView x = text("\u00d7", 18, 0xFF111827, true);
            x.setGravity(Gravity.CENTER);
            x.setBackground(UiKit.frostOval(d));
            x.setClickable(true);
            x.setOnClickListener(vw -> removeWidgetId(id));
            FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.TOP | Gravity.END);
            xl.setMargins(0, dp(6), dp(6), 0);
            box.addView(x, xl);
            return box;
        } catch (Throwable t) {
            return null;
        }
    }

    private void pickWidget() {
        if (widgetHost == null || widgetMgr == null) {
            toast("This device does not support widgets");
            return;
        }
        try {
            final List<AppWidgetProviderInfo> list = new ArrayList<>(widgetMgr.getInstalledProviders());
            if (list.isEmpty()) {
                toast("No widgets are installed on this device");
                return;
            }
            final PackageManager pm = getPackageManager();
            Collections.sort(list, (a, b) -> {
                String la = String.valueOf(a.loadLabel(pm));
                String lb = String.valueOf(b.loadLabel(pm));
                return la.compareToIgnoreCase(lb);
            });
            String[] names = new String[list.size()];
            for (int i = 0; i < names.length; i++) {
                names[i] = String.valueOf(list.get(i).loadLabel(pm));
            }
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Add widget")
                    .setItems(names, (dlg, which) -> bindWidget(list.get(which)))
                    .setNegativeButton("Cancel", null)
                    .show();
        } catch (Throwable t) {
            toast("Could not list widgets");
        }
    }

    private void bindWidget(AppWidgetProviderInfo info) {
        try {
            int id = widgetHost.allocateAppWidgetId();
            boolean ok = false;
            try {
                ok = widgetMgr.bindAppWidgetIdIfAllowed(id, info.provider);
            } catch (Throwable ignored) {
                ok = false;
            }
            if (ok) {
                pendingWidgetId = id;
                afterBind(id);
                return;
            }
            pendingWidgetId = id;
            Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
            startActivityForResult(i, REQ_BIND);
        } catch (Throwable t) {
            toast("This device cannot add that widget");
        }
    }

    private void afterBind(int id) {
        try {
            AppWidgetProviderInfo info = widgetMgr.getAppWidgetInfo(id);
            if (info != null && info.configure != null) {
                widgetHost.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null);
                return;
            }
        } catch (Throwable ignored) {
            // fall through and add it without configuring
        }
        addWidgetId(id);
        pendingWidgetId = -1;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BIND) {
            if (resultCode == RESULT_OK && pendingWidgetId != -1) {
                afterBind(pendingWidgetId);
            } else if (pendingWidgetId != -1) {
                removeWidgetId(pendingWidgetId);
                pendingWidgetId = -1;
            }
        } else if (requestCode == REQ_CONFIG) {
            if (resultCode == RESULT_OK && pendingWidgetId != -1) {
                addWidgetId(pendingWidgetId);
            } else if (pendingWidgetId != -1) {
                removeWidgetId(pendingWidgetId);
            }
            pendingWidgetId = -1;
        } else if (requestCode == REQ_WALL && resultCode == RESULT_OK && data != null && data.getData() != null) {
            setWallpaperFromUri(data.getData());
        }
    }

    // ------------------------------------------------------------ wallpaper

    private void chooseWallpaper() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(Intent.createChooser(i, "Choose wallpaper"), REQ_WALL);
        } catch (Throwable t) {
            toast("No gallery or file app found on this device");
        }
    }

    private void setWallpaperFromUri(Uri uri) {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int maxW = Math.max(dm.widthPixels, dm.heightPixels);
            int maxH = Math.min(dm.widthPixels, dm.heightPixels);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            InputStream in = getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in, null, bounds);
            in.close();
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= maxW && bounds.outHeight / (sample * 2) >= maxH) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            in = getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(in, null, opts);
            in.close();
            if (b == null) {
                throw new IllegalStateException("not an image");
            }
            FileOutputStream os = new FileOutputStream(new File(getFilesDir(), "wallpaper.jpg"));
            b.compress(Bitmap.CompressFormat.JPEG, 90, os);
            os.close();
            b.recycle();
            putBool("customWallpaper", true);
            rebuildKeepSettings();
            toast("Wallpaper set");
        } catch (Throwable t) {
            toast("Could not use that picture");
        }
    }

    // -------------------------------------------------------------- settings

    private void openSettings() {
        if (settingsOpen) {
            return;
        }
        settingsOpen = true;
        settingsView = buildSettings();
        stage.addView(settingsView, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private void closeSettings() {
        settingsOpen = false;
        if (settingsView != null) {
            stage.removeView(settingsView);
            settingsView = null;
        }
        settingsScroll = null;
    }

    /** Rebuilds the whole UI (after a setting changed) and keeps the settings panel where it was. */
    private void rebuildKeepSettings() {
        final int sy = settingsScroll != null ? settingsScroll.getScrollY() : 0;
        buildUi();
        if (settingsScroll != null) {
            final ScrollView sv = settingsScroll;
            sv.post(() -> sv.scrollTo(0, sy));
        }
    }

    private void reloadIcons() {
        loadCfg();
        lastSig = "";
        loadApps();
    }

    private LinearLayout.LayoutParams rowLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(8);
        return lp;
    }

    private TextView heading(String s) {
        TextView t = text(s.toUpperCase(Locale.ROOT), 12, 0xFF5EE1FF, true);
        t.setPadding(dp(4), dp(10), 0, dp(6));
        return t;
    }

    private TextView pill(String s) {
        TextView t = text(s, 14, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(18), dp(10), dp(18), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(0x33FFFFFF);
        t.setBackground(bg);
        t.setClickable(true);
        addPressEffect(t);
        return t;
    }

    private View settingCard(String title, String sub, View control) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(16), dp(12), dp(16), dp(12));
        r.setBackground(UiKit.glass(dp(16), d));
        r.addView(text(title, 16, Color.WHITE, true));
        if (sub != null) {
            r.addView(text(sub, 12, 0xFF9AA4C0, false));
        }
        if (control != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
            lp.topMargin = dp(10);
            r.addView(control, lp);
        }
        return r;
    }

    private View segmented(String[] labels, int sel, IntCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = text(labels[i], 14, Color.WHITE, i == sel);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(8), dp(12), dp(8), dp(12));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(12));
            bg.setColor(i == sel ? 0xFF2563EB : 0x22FFFFFF);
            t.setBackground(bg);
            t.setClickable(true);
            t.setOnClickListener(vw -> cb.run(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
            if (i < labels.length - 1) {
                lp.rightMargin = dp(8);
            }
            row.addView(t, lp);
        }
        return row;
    }

    private View slider(int min, int max, int value, String unit, IntCb cb) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final TextView val = text(value + unit, 14, 0xFF5EE1FF, true);
        box.addView(val);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(value - min);
        final int lo = min;
        final String u = unit;
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                val.setText((lo + progress) + u);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                // nothing
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                cb.run(lo + seekBar.getProgress());
            }
        });
        box.addView(sb, new LinearLayout.LayoutParams(MATCH, WRAP));
        return box;
    }

    private View toggle(boolean on, BoolCb cb) {
        Switch sw = new Switch(this);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener((btn, checked) -> cb.run(checked));
        return sw;
    }

    private View buildSettings() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xB3000000);
        overlay.setClickable(true);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable pb = new GradientDrawable();
        pb.setColor(0xF2121A33);
        pb.setCornerRadius(dp(24));
        pb.setStroke(Math.max(1, Math.round(d)), 0x33FFFFFF);
        panel.setBackground(pb);
        panel.setPadding(dp(20), dp(16), dp(20), dp(12));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(MATCH, MATCH);
        plp.setMargins(dp(48), dp(20), dp(48), dp(20));
        overlay.addView(panel, plp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text("Launcher settings", 22, Color.WHITE, true), new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView done = pill("Done");
        done.setOnClickListener(vw -> closeSettings());
        head.addView(done, new LinearLayout.LayoutParams(WRAP, WRAP));
        panel.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        settingsScroll = new ScrollView(this);
        settingsScroll.setVerticalScrollBarEnabled(false);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(0, dp(6), 0, dp(10));
        settingsScroll.addView(c, new ViewGroup.LayoutParams(MATCH, WRAP));
        panel.addView(settingsScroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        // ---- Layout
        c.addView(heading("Layout"));
        c.addView(settingCard("Dock position", "Where the dock sits on the screen",
                segmented(new String[]{"Left", "Right", "Top", "Bottom"}, dockPos, v -> {
                    putInt("dockPos", v);
                    rebuildKeepSettings();
                })), rowLp());

        // ---- Size
        c.addView(heading("Size"));
        c.addView(settingCard("App icon size", "Icons on the app pages (8 per page)",
                slider(64, 160, iconDp, " dp", v -> {
                    putInt("iconDp", v);
                    reloadIcons();
                    rebuildKeepSettings();
                })), rowLp());
        c.addView(settingCard("Dock icon size", "Icons in the dock",
                slider(40, 80, dockIconDp, " dp", v -> {
                    putInt("dockIconDp", v);
                    reloadIcons();
                    rebuildKeepSettings();
                })), rowLp());
        c.addView(settingCard("Text size", "Applies to the whole launcher",
                slider(80, 160, fontPct, " %", v -> {
                    putInt("fontPct", v);
                    rebuildKeepSettings();
                })), rowLp());

        // ---- Look
        c.addView(heading("Look"));
        c.addView(settingCard("Wallpaper", "Pick a built-in wallpaper",
                segmented(UiKit.THEME_NAMES, prefs.getBoolean("customWallpaper", false) ? -1 : themeIdx, v -> {
                    putInt("theme", v);
                    putBool("customWallpaper", false);
                    rebuildKeepSettings();
                })), rowLp());
        LinearLayout wallRow = new LinearLayout(this);
        wallRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView pickWall = pill("Choose a picture");
        pickWall.setOnClickListener(vw -> chooseWallpaper());
        wallRow.addView(pickWall, new LinearLayout.LayoutParams(WRAP, WRAP));
        if (prefs.getBoolean("customWallpaper", false)) {
            TextView clearWall = pill("Use built-in");
            clearWall.setOnClickListener(vw -> {
                putBool("customWallpaper", false);
                rebuildKeepSettings();
            });
            LinearLayout.LayoutParams cw = new LinearLayout.LayoutParams(WRAP, WRAP);
            cw.leftMargin = dp(10);
            wallRow.addView(clearWall, cw);
        }
        c.addView(settingCard("Your own wallpaper", "Use a picture from the gallery or a USB stick", wallRow), rowLp());
        c.addView(settingCard("24-hour clock", null,
                toggle(clock24, v -> {
                    putBool("clock24", v);
                    rebuildKeepSettings();
                })), rowLp());

        // ---- Dashboard
        c.addView(heading("Dashboard"));
        c.addView(settingCard("Show Google Maps on the dashboard",
                "Runs the Google Maps website inside the launcher. Turn off to save memory or if the map does not load.",
                toggle(showMap, v -> {
                    putBool("showMap", v);
                    rebuildKeepSettings();
                })), rowLp());
        TextView reload = pill("Reload map");
        reload.setOnClickListener(vw -> {
            loadMap(true);
            toast("Reloading map");
        });
        c.addView(settingCard("Map position", "Recentre on your last known location", reload), rowLp());

        // ---- Widgets
        c.addView(heading("Widgets"));
        c.addView(settingCard("Widgets page", "An extra page for Android widgets (weather, clock, ...)",
                toggle(showWidgets, v -> {
                    putBool("showWidgets", v);
                    rebuildKeepSettings();
                })), rowLp());
        TextView addW = pill("Add a widget");
        addW.setOnClickListener(vw -> pickWidget());
        c.addView(settingCard("Add widget", "Lists the widgets installed on this head unit", addW), rowLp());

        // ---- Navigation
        c.addView(heading("Navigation"));
        c.addView(settingCard("Map source",
                "Google Maps shows the website. OpenStreetMap is the map used by the built-in live navigation.",
                segmented(new String[]{"Google Maps", "OpenStreetMap"}, mapSource, v -> {
                    putInt("mapSource", v);
                    loadCfg();
                    loadMap(true);
                    rebuildKeepSettings();
                })), rowLp());
        c.addView(settingCard("Voice guidance", "Speaks the turns (needs a text-to-speech engine on the head unit)",
                toggle(voiceOn, v -> {
                    putBool("voice", v);
                    voiceOn = v;
                })), rowLp());

        // ---- Music and directions
        c.addView(heading("Music and directions"));
        TextView access = pill(notifAccessEnabled() ? "Enabled - open settings" : "Allow notification access");
        access.setOnClickListener(vw -> openNotificationAccess());
        c.addView(settingCard("Notification access",
                "Needed to show Spotify/music info and Google Maps turn-by-turn directions. Nothing leaves your device.",
                access), rowLp());

        // ---- Updates
        c.addView(heading("Updates"));
        TextView check = pill("Check for updates now");
        check.setOnClickListener(vw -> {
            closeSettings();
            checkForUpdates(true);
        });
        c.addView(settingCard("Version " + currentName, repoOk() ? "Updates come from GitHub Releases" : "Updates are not configured in this build", check), rowLp());
        c.addView(settingCard("Check automatically", "Looks for a new version every few hours",
                toggle(prefs.getBoolean("autoCheck", true), v -> {
                    putBool("autoCheck", v);
                    refreshUpdateInfo();
                })), rowLp());

        // ---- Other
        c.addView(heading("Other"));
        TextView sys = pill("Open Android settings");
        sys.setOnClickListener(vw -> openSystemSettings());
        c.addView(settingCard("System", null, sys), rowLp());
        TextView resetDock = pill("Reset dock");
        resetDock.setOnClickListener(vw -> {
            prefs.edit().remove("dock").apply();
            ensureDefaultDock();
            buildDock();
            toast("Dock reset");
        });
        c.addView(settingCard("Dock apps", "Back to the default apps", resetDock), rowLp());
        TextView resetAll = pill("Reset all settings");
        resetAll.setOnClickListener(vw -> {
            prefs.edit().clear().apply();
            reloadIcons();
            rebuildKeepSettings();
            toast("Settings reset");
        });
        c.addView(settingCard("Reset", "Restore default layout, sizes and theme", resetAll), rowLp());
        return overlay;
    }

    private void openSystemSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast("Settings not available");
        }
    }

    private void openNotificationAccess() {
        try {
            Intent i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast("Open Settings > Notification access and enable Light Launcher");
        }
    }

    // ---------------------------------------------------------------- apps

    private void openFirst(String[] pkgs, String[] keywords, String missing) {
        AppItem found = null;
        for (String p : pkgs) {
            found = find(p);
            if (found != null) {
                break;
            }
        }
        if (found == null) {
            for (AppItem a : apps) {
                String l = a.label.toLowerCase(Locale.ROOT);
                for (String k : keywords) {
                    if (l.contains(k)) {
                        found = a;
                        break;
                    }
                }
                if (found != null) {
                    break;
                }
            }
        }
        if (found == null) {
            toast(missing);
        } else {
            launch(found);
        }
    }

    private void loadApps() {
        if (loading) {
            reloadRequested = true;
            return;
        }
        loading = true;
        new Thread(() -> {
            try {
                PackageManager pm = getPackageManager();
                Intent q = new Intent(Intent.ACTION_MAIN);
                q.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> list = pm.queryIntentActivities(q, 0);

                StringBuilder sb = new StringBuilder();
                for (ResolveInfo ri : list) {
                    sb.append(ri.activityInfo.packageName).append('/')
                            .append(ri.activityInfo.name).append(';');
                }
                final String sig = sb.toString();
                if (sig.equals(lastSig)) {
                    return; // nothing changed: skip the icon work
                }

                final List<AppItem> out = new ArrayList<>();
                int px = Math.min(256, dp(Math.max(iconDp, dockIconDp)));
                for (ResolveInfo ri : list) {
                    String pkg = ri.activityInfo.packageName;
                    if (pkg.equals(getPackageName())) {
                        continue;
                    }
                    AppItem it = new AppItem();
                    it.pkg = pkg;
                    it.cn = new ComponentName(pkg, ri.activityInfo.name);
                    it.label = String.valueOf(ri.loadLabel(pm));
                    it.icon = rounded(ri.loadIcon(pm), px);
                    out.add(it);
                }
                Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
                lastSig = sig;

                ui.post(() -> {
                    apps.clear();
                    apps.addAll(out);
                    ensureDefaultDock();
                    buildDock();
                    rebuildAppPages();
                });
            } catch (Throwable t) {
                // ignore; it will be retried on the next resume
            } finally {
                loading = false;
                if (reloadRequested) {
                    reloadRequested = false;
                    ui.post(() -> loadApps());
                }
            }
        }).start();
    }

    private Bitmap rounded(Drawable dr, int size) {
        Bitmap src = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(src);
        c.drawColor(0xFF232A3D);
        dr.setBounds(0, 0, size, size);
        dr.draw(c);

        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas oc = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        oc.drawRoundRect(new RectF(0, 0, size, size), size * 0.24f, size * 0.24f, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        oc.drawBitmap(src, 0, 0, p);
        src.recycle();
        return out;
    }

    private void launch(AppItem it) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setComponent(it.cn);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
        } catch (Throwable t) {
            toast("Cannot open " + it.label);
        }
    }

    private AppItem find(String pkg) {
        for (AppItem a : apps) {
            if (a.pkg.equals(pkg)) {
                return a;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- dock

    private List<String> getDock() {
        List<String> out = new ArrayList<>();
        String s = prefs.getString("dock", "");
        if (s != null && s.length() > 0) {
            for (String p : s.split(",")) {
                if (p.length() > 0) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    private void saveDock(List<String> list) {
        prefs.edit().putString("dock", TextUtils.join(",", list)).apply();
    }

    private void ensureDefaultDock() {
        if (prefs.contains("dock") || apps.isEmpty()) {
            return;
        }
        List<String> dl = new ArrayList<>();
        for (String c : DEFAULT_DOCK) {
            if (dl.size() >= 4) {
                break;
            }
            if (find(c) != null) {
                dl.add(c);
            }
        }
        saveDock(dl);
    }

    private void toggleDock(AppItem it) {
        List<String> dl = getDock();
        if (dl.contains(it.pkg)) {
            removeFromDock(it.pkg);
            toast(it.label + " removed from dock");
            return;
        }
        if (dl.size() >= MAX_DOCK) {
            toast("Dock is full. Drag a dock icon to the top to remove it.");
            return;
        }
        dl.add(it.pkg);
        saveDock(dl);
        buildDock();
        toast(it.label + " added to dock");
    }

    private void removeFromDock(String pkg) {
        List<String> dl = getDock();
        dl.remove(pkg);
        saveDock(dl);
        buildDock();
    }

    private void startDockDrag(View v, String pkg) {
        try {
            ClipData data = ClipData.newPlainText("dock", pkg);
            View.DragShadowBuilder shadow = new View.DragShadowBuilder(v);
            boolean ok;
            if (Build.VERSION.SDK_INT >= 24) {
                ok = v.startDragAndDrop(data, shadow, pkg, 0);
            } else {
                ok = v.startDrag(data, shadow, pkg, 0);
            }
            if (ok && removeZone != null) {
                removeZone.setAlpha(1f);
            }
        } catch (Throwable t) {
            toast("Could not start dragging");
        }
    }

    private boolean onDockDrag(DragEvent e) {
        Object st = e.getLocalState();
        if (!(st instanceof String)) {
            return false;
        }
        if (e.getAction() == DragEvent.ACTION_DROP) {
            moveInDock((String) st, dropIndex(e.getX(), e.getY()));
        }
        return true;
    }

    private boolean onRemoveDrag(DragEvent e) {
        Object st = e.getLocalState();
        if (!(st instanceof String)) {
            return false;
        }
        int a = e.getAction();
        if (a == DragEvent.ACTION_DRAG_ENTERED) {
            GradientDrawable red = UiKit.frost(dp(24), d);
            red.setColor(0xF0F87171);
            removeZone.setBackground(red);
        } else if (a == DragEvent.ACTION_DRAG_EXITED) {
            removeZone.setBackground(UiKit.frost(dp(24), d));
        } else if (a == DragEvent.ACTION_DROP) {
            removeFromDock((String) st);
            toast("Removed from dock");
        } else if (a == DragEvent.ACTION_DRAG_ENDED) {
            removeZone.setAlpha(0f);
            removeZone.setBackground(UiKit.frost(dp(24), d));
        }
        return true;
    }

    private int dropIndex(float x, float y) {
        boolean vertical = dockPos == 0 || dockPos == 1;
        int n = dock.getChildCount();
        for (int i = 0; i < n; i++) {
            View c = dock.getChildAt(i);
            float mid = vertical ? c.getTop() + c.getHeight() / 2f : c.getLeft() + c.getWidth() / 2f;
            if ((vertical ? y : x) < mid) {
                return i;
            }
        }
        return n;
    }

    private void moveInDock(String pkg, int idx) {
        List<String> shown = new ArrayList<>();
        for (String p : getDock()) {
            if (find(p) != null) {
                shown.add(p);
            }
        }
        int from = shown.indexOf(pkg);
        if (from < 0) {
            return;
        }
        shown.remove(from);
        int to = idx > from ? idx - 1 : idx;
        to = Math.max(0, Math.min(shown.size(), to));
        shown.add(to, pkg);
        saveDock(shown);
        buildDock();
    }

    private void buildDock() {
        if (dock == null) {
            return;
        }
        boolean vertical = dockPos == 0 || dockPos == 1;
        dock.removeAllViews();
        int shown = 0;
        for (String pkg : getDock()) {
            final AppItem it = find(pkg);
            if (it == null) {
                continue;
            }
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(it.icon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setClickable(true);
            addPressEffect(iv);
            iv.setOnClickListener(vw -> launch(it));
            iv.setOnLongClickListener(vw -> {
                startDockDrag(vw, it.pkg);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(dockIconDp), dp(dockIconDp));
            if (vertical) {
                lp.topMargin = dp(8);
                lp.bottomMargin = dp(8);
            } else {
                lp.leftMargin = dp(10);
                lp.rightMargin = dp(10);
            }
            dock.addView(iv, lp);
            shown++;
        }
        if (shown == 0) {
            TextView hint = text("Long-press an app to pin it here", 11, 0xFF9AA4C0, false);
            hint.setGravity(Gravity.CENTER);
            dock.addView(hint);
        }
    }

    // --------------------------------------------------------------- music

    private boolean notifAccessEnabled() {
        try {
            String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
            return flat != null && flat.contains(getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private void initMedia() {
        if (!notifAccessEnabled()) {
            updateMusicCard();
            return;
        }
        try {
            ComponentName cn = new ComponentName(this, LauncherNotificationListener.class);
            if (msm == null) {
                msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            }
            if (!mediaInit) {
                msm.addOnActiveSessionsChangedListener(sessListener, cn);
                mediaInit = true;
            }
            pickController(msm.getActiveSessions(cn));
        } catch (Throwable t) {
            updateMusicCard();
        }
    }

    private void pickController(List<MediaController> list) {
        MediaController best = null;
        if (list != null) {
            for (MediaController c : list) {
                PlaybackState ps = c.getPlaybackState();
                if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
                    best = c;
                    break;
                }
                if (best == null) {
                    best = c;
                }
            }
        }
        if (mc != null) {
            try {
                mc.unregisterCallback(mcCallback);
            } catch (Throwable ignored) {
                // ignore
            }
        }
        mc = best;
        if (mc != null) {
            try {
                mc.registerCallback(mcCallback, ui);
            } catch (Throwable ignored) {
                // ignore
            }
        }
        updateMusicCard();
    }

    private Bitmap placeholder() {
        if (placeholderArt == null) {
            placeholderArt = UiKit.tile(UiKit.NOTE, dp(64), 0xFFEC4899, 0xFF7C3AED);
        }
        return placeholderArt;
    }

    private void updateMusicCard() {
        if (musicTitle == null || musicArt == null) {
            return;
        }
        if (!notifAccessEnabled()) {
            musicTitle.setText("Music");
            musicArtist.setText("Tap to allow notification access");
            musicApp.setText("Shows Spotify and other players here");
            musicArt.setImageBitmap(placeholder());
            playBtn.setKind(UiKit.PLAY);
            return;
        }
        if (mc == null) {
            musicTitle.setText("Not Playing");
            musicArtist.setText("Start Spotify or any music app");
            musicApp.setText("");
            musicArt.setImageBitmap(placeholder());
            playBtn.setKind(UiKit.PLAY);
            return;
        }
        try {
            MediaMetadata md = mc.getMetadata();
            String title = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_TITLE);
            String artist = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (artist == null && md != null) {
                artist = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            }
            Bitmap art = null;
            if (md != null) {
                art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (art == null) {
                    art = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
                }
                if (art == null) {
                    art = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                }
            }
            musicTitle.setText(title == null ? "Playing" : title);
            musicArtist.setText(artist == null ? "" : artist);
            String pkg = mc.getPackageName();
            AppItem src = pkg == null ? null : find(pkg);
            musicApp.setText(src != null ? src.label : (pkg == null ? "" : pkg));
            if (art != null) {
                musicArt.setImageBitmap(UiKit.roundBitmap(art, dp(64), dp(14)));
            } else {
                musicArt.setImageBitmap(placeholder());
            }
            PlaybackState ps = mc.getPlaybackState();
            boolean playing = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
            playBtn.setKind(playing ? UiKit.PAUSE : UiKit.PLAY);
        } catch (Throwable t) {
            musicTitle.setText("Music");
        }
    }

    // ---------------------------------------------------------- directions

    private void refreshNav() {
        if (navBanner == null) {
            return;
        }
        if (!NavState.active) {
            navBanner.setVisibility(View.GONE);
            if (navIdle != null) {
                navIdle.setVisibility(View.VISIBLE);
            }
            return;
        }
        navBanner.setVisibility(View.VISIBLE);
        if (navIdle != null) {
            navIdle.setVisibility(View.GONE);
        }
        if (navEnd != null) {
            navEnd.setVisibility(NavState.internalActive ? View.VISIBLE : View.GONE);
        }
        navTitle.setText(NavState.title);
        navText.setText(NavState.text);
        navText.setVisibility(NavState.text.length() == 0 ? View.GONE : View.VISIBLE);
        navSub.setText(NavState.sub);
        navSub.setVisibility(NavState.sub.length() == 0 ? View.GONE : View.VISIBLE);
        Bitmap ic = NavState.icon;
        if (ic == null) {
            if (navFallback == null) {
                navFallback = UiKit.glyphOnly(UiKit.NAV, dp(40), 0xFFFFFFFF);
            }
            ic = navFallback;
        }
        navIcon.setImageBitmap(ic);
    }

    // ------------------------------------------------------------- updates

    private boolean repoOk() {
        return repo.length() > 0;
    }

    private void setStatus(String s) {
        statusText = s;
        if (updateStatus != null) {
            updateStatus.setText(s);
        }
    }

    private void refreshUpdateInfo() {
        if (updateInfo == null) {
            return;
        }
        boolean on = prefs.getBoolean("autoCheck", true);
        updateInfo.setText("v" + currentName + "  -  auto-check " + (on ? "on" : "off"));
    }

    private void maybeAutoCheck() {
        if (!repoOk() || !prefs.getBoolean("autoCheck", true)) {
            return;
        }
        long last = prefs.getLong("lastCheck", 0L);
        if (System.currentTimeMillis() - last > CHECK_INTERVAL_MS) {
            checkForUpdates(false);
        }
    }

    private void checkForUpdates(final boolean manual) {
        if (!repoOk()) {
            if (manual) {
                toast("Updates are not configured in this build");
            }
            return;
        }
        if (checking) {
            return;
        }
        checking = true;
        setStatus("Checking for updates...");
        new Thread(() -> {
            final Updater.Result r = Updater.check(repo, currentCode);
            ui.post(() -> {
                checking = false;
                if (r.error != null) {
                    setStatus("Tap to check for updates");
                    if (manual) {
                        toast("Could not check: " + r.error);
                    }
                    return;
                }
                prefs.edit().putLong("lastCheck", System.currentTimeMillis()).apply();
                if (r.available) {
                    pending = r;
                    setStatus("Version " + r.latestName + " is available");
                    if (manual) {
                        showUpdateDialog(r);
                    } else {
                        toast("Light Launcher update available");
                    }
                } else {
                    pending = null;
                    setStatus("You are up to date");
                    if (manual) {
                        toast("You have the latest version");
                    }
                }
            });
        }).start();
    }

    private void showUpdateDialog(final Updater.Result r) {
        String msg = "Version " + r.latestName;
        if (r.size > 0) {
            msg += String.format(Locale.US, "  (%.1f MB)", r.size / 1048576.0);
        }
        msg += "\nInstalled: " + currentName;
        String n = r.notes == null ? "" : r.notes.trim();
        if (n.length() > 0) {
            if (n.length() > 280) {
                n = n.substring(0, 280) + "...";
            }
            msg += "\n\n" + n;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Update available")
                .setMessage(msg)
                .setPositiveButton("Install", (dlg, which) -> startDownload(r))
                .setNegativeButton("Later", null)
                .show();
    }

    private void startDownload(final Updater.Result r) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            toast("Allow \"Install unknown apps\" for Light Launcher, then tap Updates again");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Throwable ignored) {
                // no such settings screen on this firmware
            }
            return;
        }
        progressDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Downloading update")
                .setMessage("0%")
                .setCancelable(false)
                .create();
        progressDialog.show();

        new Thread(() -> {
            try {
                final File f = Updater.download(this, r.apkUrl,
                        pct -> ui.post(() -> {
                            if (progressDialog != null) {
                                progressDialog.setMessage(pct + "%");
                            }
                        }));
                ui.post(() -> {
                    dismissProgress();
                    setStatus("Installing...");
                    try {
                        Updater.install(this, f, ACTION_INSTALL);
                    } catch (Throwable err) {
                        installFailed(String.valueOf(err.getMessage()));
                    }
                });
            } catch (Throwable t) {
                final String m = String.valueOf(t.getMessage());
                ui.post(() -> {
                    dismissProgress();
                    setStatus("Download failed");
                    toast("Download failed: " + m);
                });
            }
        }).start();
    }

    private void dismissProgress() {
        if (progressDialog != null) {
            try {
                progressDialog.dismiss();
            } catch (Throwable ignored) {
                // already gone
            }
            progressDialog = null;
        }
    }

    private void installFailed(String why) {
        setStatus("Install failed - tap to retry");
        toast("Install failed: " + why);
        if (repoOk()) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/" + repo + "/releases/latest"));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable ignored) {
                // no browser on this head unit
            }
        }
    }
}
