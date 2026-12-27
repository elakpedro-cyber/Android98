package org.neo98.android;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.app.AlertDialog;
import androidx.core.os.LocaleListCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.textview.MaterialTextView;
import com.google.android.material.appbar.MaterialToolbar;
import android.content.*;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends AppCompatActivity {
    private static final int PICK_ZIP = 98;
    private static final int PICK_ISO = 99; private static final int PICK_GAME=100, PICK_SHARED=101;
    private Button isoButton, installButton, cancelInstallButton;
    private TextView isoLabel, setupHelp;
    private ProgressBar installProgress;
    private EditText productKey;
    private Uri selectedIso;
    private boolean installing, preflighting, visible;
    private volatile boolean backendInstalling;
    private final java.util.concurrent.atomic.AtomicBoolean cancelRequested=new java.util.concurrent.atomic.AtomicBoolean();
    private final Runnable pollInstall=new Runnable() {
        @Override public void run() {
            if(!installing) return;
            if(backendInstalling) {
                try {
                    String state=localizedStatus(IsoImport.redact(NativeBridge.nativeInstallStatus()));
                    if(!state.isEmpty() && !cancelRequested.get()) detail.setText(state);
                } catch(Throwable ignored) {}
            }
            frameHandler.postDelayed(this,500);
        }
    };
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private File drive, output, sharedRoot;
    private Uri sharedUri;
    private Button sharedButton, sharedRefreshButton, sharedDisconnectButton;
    private TextView sharedState;
    private DriveStore driveStore;
    private String selected;
    private List<String> executables = Collections.emptyList();
    private TextView status, detail, selection;
    private Button importButton, gameImportButton, chooseButton, launchButton, fullscreenLaunchButton, desktopButton, safeDesktopButton, stopButton, mouseButton, smokeButton, gpuSmokeButton, d3dProbeButton, graphicsProbeButton;
    private GuestCursorView preview;
    private boolean fastCursor, cursorBridgeFailed;
    private boolean busy, running;
    private Button cpuButton, profileButton,editLayoutButton;
    private Button networkButton,guestNetworkButton,networkProbeButton,lanProbeButton;
    private boolean wanPreferred,wanSessionAllowed;
    private boolean fexAvailable,cpuFex;
    private GuestKeyboardView guestKeyboard;
    private FrameLayout homeStage,guestSurface;
    private TextView performanceOverlay;
    private Button performanceButton;
    private final PerformanceSampler performanceSampler=new PerformanceSampler();
    private boolean performanceEnabled,performanceBridgeFailed;
    private long performanceCallbacks,performanceCopies;
    private LinearLayout controls, homeUi, homeContent, setupSection, gameSection, diagnosticsSection;
    private Button setupToggle, diagnosticsToggle, appearanceButton, languageButton;
    private int appearanceMode=AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    private boolean initialNight, pendingThemeUpdate;
    private boolean setupExpanded=true, diagnosticsExpanded=false, driveReadyBefore=false;
    private ScrollView scroll;
    private Button touchModeButton;
    private OnBackPressedCallback guestBack;
    private FrameLayout desktopStage;
    private boolean scrollMode, fullscreenDesktop;
    private int savedOrientation;
    private int overlayMouseButtons=0, frameWidth=0, frameHeight=0;
    private InputProfile runProfile=InputProfile.DESKTOP;
    private String activeExe;
    private GameControlOverlay gameOverlay;
    private GameControlEditorView controlEditor;
    private FrameLayout launcherEditorStage;
    private String editorExe;
    private boolean editorRunning,editorReturnWindowed,editorPreviousMenu;
    private int editorOrientation;
    private final GesturePointer gesturePointer=new GesturePointer(new GesturePointer.Sink(){
        public void pointer(int x,int y,int buttons){if(running)try{NativeBridge.nativePointer(x,y,buttons);}catch(Throwable ignored){}}
        public void relative(int dx,int dy,int buttons){sendRelative(dx,dy,buttons);}
        public void wheel(int delta){if(running)try{NativeBridge.nativeWheel(delta);}catch(Throwable ignored){}}
    });
    private final RelativeTouch relativeTouch=new RelativeTouch((dx,dy)->sendRelative(dx,dy,overlayMouseButtons));
    private long frameStamp=0; private Bitmap liveFrame; private int[] livePixels;
    private final android.os.Handler frameHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final RefreshRateDetector refreshDetector=new RefreshRateDetector();
    private DisplayManager displayManager;
    private boolean displayListening;
    private int displayId=-1;
    private TextView homeRefresh, guestRefresh;
    private float lastReported=-1,lastObserved=-1,lastEffective=-1,lastNativeRefresh=-1;
    private boolean refreshBridgeFailed;
    private long lastDisplayQuery=0,lastUiStatus=0;
    private final DisplayManager.DisplayListener displayListener=new DisplayManager.DisplayListener(){
        public void onDisplayAdded(int id){if(visible)updateDisplayRate();}
        public void onDisplayRemoved(int id){if(visible)updateDisplayRate();}
        public void onDisplayChanged(int id){if(visible&&(id==displayId||displayId<0))updateDisplayRate();}
    };
    private final Choreographer.FrameCallback pollFrame=new Choreographer.FrameCallback(){
        @Override public void doFrame(long time){
            if(!visible)return;
            long now=System.nanoTime();
            if(lastDisplayQuery==0||now-lastDisplayQuery>=500000000L){
                lastDisplayQuery=now;
                updateDisplayRate();
            }
            refreshDetector.frame(time,now);
            publishRefresh();
            if(running){
                // The producer's cap controls creation of new frames. Poll
                // each actual VSync; the native stamp prevents stale copies.
                showFrameIfNew();
                if(fastCursor){
                    try { preview.pollCursor(frameWidth,frameHeight,now); }
                    catch(RuntimeException | LinkageError e){disableFastCursor();cursorBridgeFailed=true;}
                }
                if(performanceEnabled){performanceCallbacks++;updatePerformance(now);}
                if(time-lastUiStatus>=250000000L){
                    lastUiStatus=time;
                    try {String state=localizedStatus(NativeBridge.nativeStatus());if(state!=null&&!state.isEmpty()&&stopButton.isEnabled()&&!state.contentEquals(detail.getText()))detail.setText(state);}catch(Throwable ignored){}
                }
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };
    private void startGuestFrames(){
        Choreographer.getInstance().removeFrameCallback(pollFrame);
        lastUiStatus=lastDisplayQuery=0;
        resetPerformance();
        if(visible)Choreographer.getInstance().postFrameCallback(pollFrame);
    }
    private void stopGuestFrames(){Choreographer.getInstance().removeFrameCallback(pollFrame);}
    private void startRefreshMonitoring(){
        displayManager=(DisplayManager)getSystemService(DISPLAY_SERVICE);
        if(displayManager!=null&&!displayListening){
            displayManager.registerDisplayListener(displayListener,frameHandler); displayListening=true;
        }
        refreshDetector.reset();
        updateDisplayRate();
        startGuestFrames();
    }
    private void stopRefreshMonitoring(){
        stopGuestFrames();resetPerformance();
        if(displayManager!=null&&displayListening){
            displayManager.unregisterDisplayListener(displayListener); displayListening=false;
        }
        refreshDetector.reset(); publishRefresh();
    }
    private void updateDisplayRate(){
        float hz=0;int id=-1;
        try {
            Display d=android.os.Build.VERSION.SDK_INT>=30?getDisplay():getWindowManager().getDefaultDisplay();
            if(d==null)d=getWindowManager().getDefaultDisplay();
            if(d!=null){id=d.getDisplayId();hz=d.getRefreshRate();}
        } catch(RuntimeException ignored){}
        if(displayId!=-1&&id!=displayId)refreshDetector.reset();
        displayId=id;
        refreshDetector.setReported(hz);
        publishRefresh();
    }
    private String refreshHz(float hz,boolean measuring){
        if(hz<=0)return getString(measuring?R.string.refresh_measuring:R.string.refresh_unavailable);
        java.util.Locale locale=getResources().getConfiguration().getLocales().get(0);
        String value=Math.abs(hz-Math.round(hz))<0.05f?
            String.format(locale,"%d",Math.round(hz)):String.format(locale,"%.1f",hz);
        return getString(R.string.refresh_hz,value);
    }
    private void publishRefresh(){
        float reported=refreshDetector.reported(),observed=refreshDetector.observed(),effective=refreshDetector.effective();
        if(!refreshBridgeFailed&&NativeBridge.available()&&Math.abs(lastNativeRefresh-effective)>0.05f){
            try { NativeBridge.nativeSetRefreshRate(effective);lastNativeRefresh=effective; }
            catch(LinkageError e){refreshBridgeFailed=true;android.util.Log.w("Neo98Refresh","native refresh setter unavailable");}
        }
        if(Math.abs(lastReported-reported)<0.05f&&Math.abs(lastObserved-observed)<0.05f&&Math.abs(lastEffective-effective)<0.05f)return;
        lastReported=reported;lastObserved=observed;lastEffective=effective;
        String summary=getString(R.string.refresh_summary,refreshHz(reported,false),refreshHz(observed,true),refreshHz(effective,false));
        if(homeRefresh!=null)homeRefresh.setText(summary);
        if(guestRefresh!=null)guestRefresh.setText(summary);
        android.util.Log.i("Neo98Refresh",String.format(java.util.Locale.ROOT,"display=%d reported=%.2f observed=%.2f effective=%.2f",displayId,reported,observed,effective));
    }

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private int role(int attr) {
        return MaterialColors.getColor(this,attr,Color.GRAY);
    }
    private int surface(){return role(com.google.android.material.R.attr.colorSurface);}
    private int onSurface(){return role(com.google.android.material.R.attr.colorOnSurface);}
    private int muted(){return role(com.google.android.material.R.attr.colorOnSurfaceVariant);}
    private boolean isNight() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
    }
    private TextView label(String text, int size) {
        TextView t = new MaterialTextView(this); t.setText(text); t.setTextSize(size); t.setTextColor(onSurface());
        return t;
    }
    private ColorStateList enabledColors(int normal,int disabled){
        return new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{disabled,normal});
    }
    private int overlay(int color,float opacity){return MaterialColors.layer(surface(),color,opacity);}
    private Button button(String text, View.OnClickListener listener) {
        MaterialButton b = new MaterialButton(this);
        b.setText(text); b.setAllCaps(false); b.setOnClickListener(listener);
        b.setTextSize(14); b.setMinHeight(dp(48)); b.setMinimumWidth(0); b.setMinWidth(0); b.setInsetTop(dp(4)); b.setInsetBottom(dp(4));
        b.setCornerRadius(dp(24)); b.setElevation(0f);
        tonal(b);
        return b;
    }
    private void tonal(MaterialButton b) {
        b.setBackgroundTintList(enabledColors(role(com.google.android.material.R.attr.colorSecondaryContainer),overlay(onSurface(),0.12f)));
        b.setTextColor(enabledColors(role(com.google.android.material.R.attr.colorOnSecondaryContainer),overlay(onSurface(),0.38f)));
    }
    private void primary(Button button) {
        MaterialButton b=(MaterialButton)button;
        b.setBackgroundTintList(enabledColors(role(androidx.appcompat.R.attr.colorPrimary),overlay(onSurface(),0.12f)));
        b.setTextColor(enabledColors(role(com.google.android.material.R.attr.colorOnPrimary),overlay(onSurface(),0.38f)));
    }
    private LinearLayout section(LinearLayout parent) {
        MaterialCardView card=new MaterialCardView(this);
        card.setRadius(dp(20)); card.setCardElevation(0f);
        card.setCardBackgroundColor(role(com.google.android.material.R.attr.colorSurfaceContainerLow));
        card.setStrokeWidth(0);
        LinearLayout group=new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setPadding(dp(16),dp(14),dp(16),dp(14));
        card.addView(group,new android.widget.FrameLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(12); parent.addView(card,lp);
        return group;
    }
    private void sectionVisible(LinearLayout group,boolean yes){
        ((View)group.getParent()).setVisibility(yes?View.VISIBLE:View.GONE);
    }
    private void heading(LinearLayout parent,String text) {
        TextView t=label(text,20); t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        t.setPadding(0,0,0,dp(8)); parent.addView(t);
    }
    private TextInputLayout field(String hint,EditText edit){
        TextInputLayout field=new TextInputLayout(this);
        field.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        edit.setHint(null); edit.setBackground(null);
        edit.setPadding(dp(14),dp(14),dp(14),dp(14)); edit.setMinHeight(dp(56));
        field.setHint(hint);
        field.setBoxCornerRadii(dp(12),dp(12),dp(12),dp(12));
        field.addView(edit,new LinearLayout.LayoutParams(-1,-2));
        return field;
    }
    private String profileLabel(InputProfile profile){
        switch(profile){
            case DESKTOP: return getString(R.string.profile_desktop);
            case DIRECT: return getString(R.string.profile_direct);
            case CURSOR: return getString(R.string.profile_cursor);
            case WASD: return getString(R.string.profile_wasd);
            case ARROWS: return getString(R.string.profile_arrows);
            case CUSTOM: return getString(R.string.profile_custom);
            default: throw new AssertionError(profile);
        }
    }
    private String languageLabel(){
        LocaleListCompat list=AppCompatDelegate.getApplicationLocales();
        if(list.isEmpty())return getString(R.string.language_system);
        return "ru".equals(list.get(0).getLanguage())?getString(R.string.language_russian):getString(R.string.language_english);
    }
    private void chooseLanguage(){
        if(busy)return;
        final String[] choices={getString(R.string.language_system),getString(R.string.language_english),getString(R.string.language_russian)};
        final String[] tags={"","en","ru"};
        LocaleListCompat list=AppCompatDelegate.getApplicationLocales();
        int checked=list.isEmpty()?0:"ru".equals(list.get(0).getLanguage())?2:1;
        new MaterialAlertDialogBuilder(this).setTitle(R.string.language_title)
            .setSingleChoiceItems(choices,checked,(dialog,i)->{
                dialog.dismiss();
                if(i==checked)return;
                Runnable change=()->AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[i]));
                if(productKey!=null && productKey.length()>0){
                    new MaterialAlertDialogBuilder(this).setTitle(R.string.change_language)
                        .setMessage(R.string.unsaved_key)
                        .setPositiveButton(R.string.change_language_confirm,(d,w)->change.run())
                        .setNegativeButton(R.string.cancel,null).show();
                } else change.run();
            }).setNegativeButton(R.string.cancel,null).show();
    }
    // Localize known native status messages, preserving technical details and error codes.
    private String localizedStatus(String text){
        if(text==null||text.isEmpty()||!"ru".equals(getResources().getConfiguration().getLocales().get(0).getLanguage()))return text;
        if(text.startsWith("Installer ready: Python, FAT tools, OCR and real QEMU BIOS boot verified"))return getString(R.string.native_ready)+text.substring(72).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Verifying standalone Python, FAT, OCR and QEMU BIOS"))return getString(R.string.native_verify)+text.substring(51).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Starting genuine Windows 98 SE Setup from user ISO"))return getString(R.string.native_start_setup)+text.substring(50).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Windows Setup completed; Drive C validated"))return getString(R.string.native_setup_done)+text.substring(42).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Setup cancelled"))return getString(R.string.native_setup_cancelled)+text.substring(15).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Installer process timed out"))return getString(R.string.native_setup_timeout)+text.substring(27).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Installer preflight failed, code "))return getString(R.string.native_preflight_failed)+text.substring(33).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Installer failure: "))return getString(R.string.native_installer_error)+text.substring(19).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Installer configuration failed: "))return getString(R.string.native_config_failed)+text.substring(32).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Loading Windows runtime data; CPU: "))return getString(R.string.native_load_runtime)+text.substring(35).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Guest started; CPU: "))return getString(R.string.native_guest_started)+text.substring(20).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Guest stopped by host"))return getString(R.string.native_guest_stopped)+text.substring(21).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Guest exited with code "))return getString(R.string.native_guest_exited)+text.substring(23).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Guest failed: "))return getString(R.string.native_guest_failed)+text.substring(14).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Guest startup failed: "))return getString(R.string.native_guest_startup_failed)+text.substring(22).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Guest reached input wait; frame.png captured"))return getString(R.string.native_guest_input_wait)+text.substring(44).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Guest reached 30-second observation limit; frame.png captured"))return getString(R.string.native_guest_limit)+text.substring(61).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: checking the ISO"))return getString(R.string.native_setup_iso)+text.substring(23).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: preparing the installation disk"))return getString(R.string.native_setup_disk)+text.substring(38).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: starting headless Windows 98 installation"))return getString(R.string.native_setup_start)+text.substring(48).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: DOS started"))return getString(R.string.native_dos)+text.substring(18).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: installation CD found"))return getString(R.string.native_cd)+text.substring(28).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: C: made bootable"))return getString(R.string.native_bootable)+text.substring(23).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: Windows Setup started"))return getString(R.string.native_setup_started)+text.substring(28).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: Windows reached the first desktop"))return getString(R.string.native_first_desktop)+text.substring(40).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: guest reboot; restarting QEMU"))return getString(R.string.native_reboot)+text.substring(36).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: copying the installation into "))return getString(R.string.native_copy_setup)+text.substring(37).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: importing the registry and generating assets"))return getString(R.string.native_registry)+text.substring(51).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: recording checksums"))return getString(R.string.native_checksum)+text.substring(26).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: ERROR: "))return getString(R.string.native_setup_error)+text.substring(14).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("setup: cancelled"))return getString(R.string.native_setup_cancel)+text.substring(16).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("Windows 98 ready: drive C: is "))return getString(R.string.native_windows_ready)+text.substring(30).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("installer: FAT tools and OCR model verified"))return getString(R.string.native_setup_tools)+text.substring(43).replace("; renderer: ",getString(R.string.native_renderer));
        if(text.startsWith("installer: real QEMU TCG BIOS boot and framebuffer capture passed"))return getString(R.string.native_setup_bios)+text.substring(65).replace("; renderer: ",getString(R.string.native_renderer));
        return text;
    }
    private String appearanceLabel(){
        return appearanceMode==AppCompatDelegate.MODE_NIGHT_YES?getString(R.string.theme_dark):
            appearanceMode==AppCompatDelegate.MODE_NIGHT_NO?getString(R.string.theme_light):getString(R.string.theme_system);
    }
    private void chooseAppearance(){
        if(busy)return;
        final String[] choices={getString(R.string.system_default),getString(R.string.theme_light),getString(R.string.theme_dark)};
        final int[] modes={AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,AppCompatDelegate.MODE_NIGHT_NO,AppCompatDelegate.MODE_NIGHT_YES};
        int checked=appearanceMode==modes[1]?1:appearanceMode==modes[2]?2:0;
        new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.appearance))
            .setSingleChoiceItems(choices,checked,(dialog,i)->{
                dialog.dismiss();
                if(appearanceMode==modes[i])return;
                Runnable change=()->{
                    appearanceMode=modes[i];
                    getPreferences(MODE_PRIVATE).edit().putInt("appearance_mode",appearanceMode).apply();
                    recreate();
                };
                if(productKey!=null && productKey.length()>0){
                    new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.change_appearance))
                        .setMessage(getString(R.string.unsaved_key))
                        .setPositiveButton(getString(R.string.change_theme),(d,w)->change.run()).setNegativeButton(getString(R.string.cancel),null).show();
                } else change.run();
            }).setNegativeButton(getString(R.string.cancel),null).show();
    }
    private void applySystemBarAppearance(){
        boolean light=!isNight();
        if(android.os.Build.VERSION.SDK_INT>=30){
            WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){
                int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(light?mask:0,mask);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(light?View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0);
            getWindow().setStatusBarColor(surface()); getWindow().setNavigationBarColor(surface());
        }
    }
    private void updateSections() {
        boolean ready=desktopExecutable()!=null;
        if(ready!=driveReadyBefore) { setupExpanded=!ready; driveReadyBefore=ready; }
        if(!ready || installing)setupExpanded=true;
        sectionVisible(setupSection,setupExpanded);
        setupToggle.setText(!ready?getString(R.string.windows_setup):setupExpanded?getString(R.string.hide_windows_setup):getString(R.string.windows_setup_import));
        setupToggle.setVisibility(ready?View.VISIBLE:View.GONE);
        setupToggle.setEnabled(ready&&!busy);
        sectionVisible(gameSection,ready);
        desktopButton.setVisibility(ready?View.VISIBLE:View.GONE);
        sectionVisible(diagnosticsSection,diagnosticsExpanded);
        diagnosticsToggle.setText(diagnosticsExpanded?getString(R.string.hide_diagnostics):getString(R.string.advanced_diagnostics));
    }
    @Override public void onCreate(Bundle state) {
        appearanceMode=getPreferences(MODE_PRIVATE).getInt("appearance_mode",AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        getDelegate().setLocalNightMode(appearanceMode);
        super.onCreate(state);
        guestBack=new OnBackPressedCallback(false){
            @Override public void handleOnBackPressed(){
                if(controlEditor!=null)controlEditor.requestCancel();
                else if(guestKeyboardVisible())closeGuestKeyboard();
                else if(fullscreenDesktop && running)toggleDesktopControls();
                else if(busy)Toast.makeText(MainActivity.this,getString(R.string.wait_operation),Toast.LENGTH_SHORT).show();
            }
        };
        getOnBackPressedDispatcher().addCallback(this,guestBack);
        initialNight=isNight();
        if(state!=null){
            selectedIso=state.getParcelable("selectedIso");
            setupExpanded=state.getBoolean("setupExpanded",true);
            diagnosticsExpanded=state.getBoolean("diagnosticsExpanded",false);
        }
        drive = new File(getFilesDir(), "drive_c");
        driveStore=new DriveStore(getFilesDir());
        output = new File(getFilesDir(), "run_output");
        sharedRoot = new File(getFilesDir(),"Downloads");
        String storedTree=getPreferences(MODE_PRIVATE).getString("shared_download_tree",null);
        sharedUri=storedTree==null?null:Uri.parse(storedTree);
        selected = getPreferences(MODE_PRIVATE).getString("exe", null);
        try {
            fexAvailable=NativeBridge.available() && NativeBridge.nativeFexAvailable();
            cpuFex=fexAvailable && getPreferences(MODE_PRIVATE).getBoolean("cpu_fex",false);
            if(NativeBridge.available() && !NativeBridge.nativeSelectCpu(cpuFex)) cpuFex=false;
        } catch(Throwable ignored){ fexAvailable=false; cpuFex=false; }
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(surface());
        scroll = new ScrollView(this);
        LinearLayout ui = new LinearLayout(this); ui.setOrientation(LinearLayout.VERTICAL); ui.setPadding(dp(16),dp(6),dp(16),dp(24));
        ui.setBackgroundColor(surface());
        homeUi=root; homeContent=ui; scroll.addView(ui); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        homeStage=new FrameLayout(this); homeStage.addView(root,new FrameLayout.LayoutParams(-1,-1)); setContentView(homeStage);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            }
            return insets;
        });
        MaterialToolbar toolbar=new MaterialToolbar(this);
        toolbar.setTitle("Neo98");
        toolbar.setSubtitle(getString(R.string.version_subtitle));
        toolbar.setTitleTextColor(onSurface()); toolbar.setSubtitleTextColor(muted());
        toolbar.setBackgroundColor(surface());
        root.addView(toolbar,0,new LinearLayout.LayoutParams(-1,dp(64)));
        appearanceButton=button(getString(R.string.appearance_prefix)+appearanceLabel(),v->chooseAppearance());
        ui.addView(appearanceButton);
        languageButton=button(getString(R.string.language_prefix)+languageLabel(),v->chooseLanguage());
        ui.addView(languageButton);
        ui.setFocusableInTouchMode(true); ui.requestFocus();
        applySystemBarAppearance();
        LinearLayout runtime=section(ui);
        heading(runtime,"Windows 98");
        desktopButton=button(getString(R.string.start_windows),v->launchDesktop());
        desktopButton.setTextSize(16); primary(desktopButton);
        runtime.addView(desktopButton,new LinearLayout.LayoutParams(-1,dp(60)));
        cpuButton=button(cpuLabel(),v->chooseCpu());
        cpuButton.setVisibility(fexAvailable?View.VISIBLE:View.GONE);
        runtime.addView(cpuButton);
        wanPreferred=getPreferences(MODE_PRIVATE).getBoolean("guest_network_enabled",GuestNetworkPolicy.DEFAULT_ENABLED);
        networkButton=button("",v->toggleGuestNetwork());
        runtime.addView(networkButton,new LinearLayout.LayoutParams(-1,-2));
        Button lanIpButton=button(getString(R.string.lan_ip_button),v->showLanIp());
        runtime.addView(lanIpButton,new LinearLayout.LayoutParams(-1,-2));
        TextView networkHelp=label(getString(R.string.network_help),12);
        networkHelp.setPadding(0,0,0,dp(6));runtime.addView(networkHelp);
        updateNetworkUi();

        TextView intro = label(getString(R.string.intro), 15);
        intro.setPadding(0,dp(12),0,dp(16)); runtime.addView(intro);
        status = label(getString(R.string.checking_runtime),14); runtime.addView(status);
        homeRefresh=label("",12); homeRefresh.setTextColor(muted()); runtime.addView(homeRefresh);
        detail = label("",13); detail.setTextIsSelectable(true); detail.setPadding(0,dp(8),0,dp(14)); runtime.addView(detail);
        setupToggle=button(getString(R.string.windows_setup_import),v->{setupExpanded=!setupExpanded;updateSections();});
        ui.addView(setupToggle);
        setupSection=section(ui);
        TextView installTitle=label(getString(R.string.windows_se_setup),19);
        installTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        installTitle.setPadding(0,dp(12),0,dp(6));
        setupSection.addView(installTitle);
        isoButton=button(getString(R.string.choose_iso),v->pickIso()); setupSection.addView(isoButton);
        isoLabel=label(selectedIso==null?getString(R.string.no_iso):getString(R.string.iso_selected),13); setupSection.addView(isoLabel);
        productKey=new TextInputEditText(this);
        productKey.setSingleLine(true);
        productKey.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        productKey.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        productKey.setSaveEnabled(false);
        productKey.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        productKey.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        TextInputLayout keyField=field(getString(R.string.key_hint),productKey);
        keyField.setHelperText(getString(R.string.key_help));
        setupSection.addView(keyField);
        installButton=button(getString(R.string.install_windows),v->startInstall()); primary(installButton); setupSection.addView(installButton);
        cancelInstallButton=button(getString(R.string.cancel_install),v->cancelInstall()); setupSection.addView(cancelInstallButton);
        installProgress=new LinearProgressIndicator(this); installProgress.setIndeterminate(true); setupSection.addView(installProgress);
        setupHelp=label(NativeBridge.installerAvailable() ?
            getString(R.string.setup_help) :
            getString(R.string.setup_unavailable),13);
        setupHelp.setPadding(0,dp(6),0,dp(12)); setupSection.addView(setupHelp);
        importButton = button(getString(R.string.import_prepared), v -> pickZip()); setupSection.addView(importButton);
        TextView help = label(getString(R.string.zip_help),13);
        help.setPadding(0,dp(6),0,dp(14)); setupSection.addView(help);
        gameSection=section(ui);
        heading(gameSection,getString(R.string.games_apps));
        gameImportButton=button(getString(R.string.import_game),v->pickGame());
        gameSection.addView(gameImportButton);
        heading(gameSection,getString(R.string.shared_title));
        sharedState=label("",13); gameSection.addView(sharedState);
        sharedButton=button(getString(R.string.shared_choose),v->pickSharedFolder()); gameSection.addView(sharedButton);
        sharedRefreshButton=button(getString(R.string.shared_refresh),v->syncSharedFolder(sharedUri,false)); gameSection.addView(sharedRefreshButton);
        sharedDisconnectButton=button(getString(R.string.shared_disconnect),v->disconnectSharedFolder()); gameSection.addView(sharedDisconnectButton);
        TextView sharedHint=label(getString(R.string.shared_help),13); sharedHint.setPadding(0,dp(6),0,dp(10)); gameSection.addView(sharedHint);
        chooseButton = button(getString(R.string.select_exe),v -> chooseExecutable()); gameSection.addView(chooseButton);
        selection = label("",14); selection.setPadding(0,dp(6),0,dp(12)); gameSection.addView(selection);
        profileButton=button(getString(R.string.select_profile),v->chooseInputProfile(false));
        gameSection.addView(profileButton);
        editLayoutButton=button(getString(R.string.editor_open),v->openControlEditor(false));
        gameSection.addView(editLayoutButton);
        launchButton = button(getString(R.string.run_exe),v -> launch()); primary(launchButton); gameSection.addView(launchButton);
        fullscreenLaunchButton=button(getString(R.string.run_fullscreen),v->launchExecutable(selected,true));
        gameSection.addView(fullscreenLaunchButton);
        TextView hint = label(getString(R.string.controls_help),13);
        hint.setPadding(0,dp(6),0,dp(14)); gameSection.addView(hint);
        diagnosticsToggle=button(getString(R.string.advanced_diagnostics),v->{diagnosticsExpanded=!diagnosticsExpanded;updateSections();});
        ui.addView(diagnosticsToggle);
        diagnosticsSection=section(ui);
        safeDesktopButton=button(getString(R.string.start_safe_mode),v->launchDesktop(true)); diagnosticsSection.addView(safeDesktopButton);
        smokeButton=button(getString(R.string.test_cpu),v->cpuSmoke()); diagnosticsSection.addView(smokeButton);
        gpuSmokeButton=button(getString(R.string.test_gpu),v->gpuSmoke()); diagnosticsSection.addView(gpuSmokeButton);
        d3dProbeButton=button(getString(R.string.test_d3d6),v->runDirect3DTest()); diagnosticsSection.addView(d3dProbeButton);
        graphicsProbeButton=button(getString(R.string.graphics_tests),v->chooseGraphicsProbe());
        diagnosticsSection.addView(graphicsProbeButton);
        networkProbeButton=button(getString(R.string.network_test),v->{
            if(!wanPreferred){Toast.makeText(this,R.string.network_test_off,Toast.LENGTH_LONG).show();return;}
            runGraphicsProbe("NETCHECK.EXE","probes/NETCHECK.EXE");
        });
        diagnosticsSection.addView(networkProbeButton);
        lanProbeButton=button(getString(R.string.lan_test),v->runGraphicsProbe("LANCHK16.EXE","probes/LANCHK16.EXE"));
        diagnosticsSection.addView(lanProbeButton);
        TextView about=label(getString(R.string.about),12);
        about.setPadding(0,dp(6),0,dp(8)); diagnosticsSection.addView(about);
        preview = new GuestCursorView(this); preview.setAdjustViewBounds(true); preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setBackgroundColor(0xff141414); preview.setVisibility(View.GONE);
        guestSurface=new FrameLayout(this);
        guestSurface.addView(preview,new FrameLayout.LayoutParams(-1,-2));
        performanceOverlay=new TextView(this);
        performanceOverlay.setTypeface(Typeface.MONOSPACE);
        performanceOverlay.setTextSize(11);performanceOverlay.setTextColor(Color.WHITE);
        performanceOverlay.setShadowLayer(dp(1),0,0,Color.BLACK);
        performanceOverlay.setBackgroundColor(0x78000000);
        performanceOverlay.setPadding(dp(5),dp(3),dp(5),dp(3));
        performanceOverlay.setClickable(false);performanceOverlay.setFocusable(false);
        performanceOverlay.setVisibility(View.GONE);
        FrameLayout.LayoutParams osdParams=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);
        osdParams.setMargins(dp(4),dp(4),dp(4),0);
        guestSurface.addView(performanceOverlay,osdParams);
        guestSurface.setOnApplyWindowInsetsListener((view,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets cutout=insets.getInsets(android.view.WindowInsets.Type.displayCutout());
                FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)performanceOverlay.getLayoutParams();
                int top=dp(4)+(fullscreenDesktop?cutout.top:0),right=dp(4)+(fullscreenDesktop?cutout.right:0);
                if(lp.topMargin!=top||lp.rightMargin!=right){lp.topMargin=top;lp.rightMargin=right;performanceOverlay.setLayoutParams(lp);}
            }
            return insets;
        });
        ui.addView(guestSurface,new LinearLayout.LayoutParams(-1,-2));
        preview.setOnTouchListener((view,event)->onGuestPointer(event));
        preview.setOnGenericMotionListener((view,event)->onPhysicalMouse(event));
        controls=new LinearLayout(this); controls.setOrientation(LinearLayout.VERTICAL); controls.setVisibility(View.GONE);
        root.addView(controls,new LinearLayout.LayoutParams(-1,-2)); controls.setBackgroundColor(role(com.google.android.material.R.attr.colorSurfaceContainer)); controls.setPadding(dp(8),0,dp(8),dp(4));
        guestRefresh=label("",12); guestRefresh.setTextColor(muted()); guestRefresh.setPadding(dp(8),dp(4),dp(8),0); controls.addView(guestRefresh);
        LinearLayout row=new LinearLayout(this);
        stopButton=button(getString(R.string.stop_guest),v->{
            try { closeGuestKeyboard(); disableFastCursor(); NativeBridge.nativeStop(); detail.setText(getString(R.string.stopping_guest)); }
            catch (Throwable e) { detail.setText(getString(R.string.stop_failed)+e); }
        });
        mouseButton=button(getString(R.string.desktop_controls),v->chooseInputProfile(true));
        touchModeButton=button(getString(R.string.touch_mouse),v->{
            scrollMode=!scrollMode;
            releaseInputs();
            preview.getParent().requestDisallowInterceptTouchEvent(false);
            touchModeButton.setText(scrollMode?getString(R.string.touch_scroll):getString(R.string.touch_mouse));
        });
        row.addView(stopButton,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(mouseButton,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(touchModeButton,new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(row);
        Button keyboardButton=button(getString(R.string.type_guest),v->openGuestKeyboard());
        performanceEnabled=getPreferences(MODE_PRIVATE).getBoolean("performance_osd",false);
        performanceButton=button("",v->{
            performanceEnabled=!performanceEnabled;
            getPreferences(MODE_PRIVATE).edit().putBoolean("performance_osd",performanceEnabled).apply();
            updatePerformanceButton();resetPerformance();
        });
        updatePerformanceButton();
        LinearLayout keyboardRow=new LinearLayout(this);
        keyboardRow.addView(keyboardButton,new LinearLayout.LayoutParams(0,-2,1));
        keyboardRow.addView(performanceButton,new LinearLayout.LayoutParams(0,-2,1));
        Button layoutEditorButton=button(getString(R.string.editor_open),v->openControlEditor(true));
        keyboardRow.addView(layoutEditorButton,new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(keyboardRow);
        guestNetworkButton=button("",v->toggleGuestNetwork());
        Button guestLanButton=button(getString(R.string.lan_ip_button),v->showLanIp());
        LinearLayout networkRow=new LinearLayout(this);
        networkRow.addView(guestNetworkButton,new LinearLayout.LayoutParams(0,-2,2));
        networkRow.addView(guestLanButton,new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(networkRow);
        updateNetworkUi();
        guestKeyboard=new GuestKeyboardView(this,this::sendGuestKey,this::closeGuestKeyboard);
        guestKeyboard.setVisibility(View.GONE);
        status.setText(NativeBridge.available() ? getString(R.string.runtime_loaded) : getString(R.string.runtime_unavailable));
        detail.setText(NativeBridge.available() ? "" : NativeBridge.failure());
        restoreAndScan();
    }

    private void updateScreenFlag() {
        if(visible && (installing || preflighting || running)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    @Override protected void onResume() {
        super.onResume(); visible=true; updateScreenFlag(); if(fullscreenDesktop) immersive(true); else applySystemBarAppearance(); startRefreshMonitoring();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putParcelable("selectedIso",selectedIso);
        out.putBoolean("setupExpanded",setupExpanded);
        out.putBoolean("diagnosticsExpanded",diagnosticsExpanded);
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        if(appearanceMode==AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM && isNight()!=initialNight){
            if(busy||controlEditor!=null)pendingThemeUpdate=true; else recreate();
        }
    }
    @Override protected void onPause() {
        closeGuestKeyboard(); releaseInputs(); preview.clearCursor(); visible=false; stopRefreshMonitoring(); updateScreenFlag(); super.onPause();
    }

    @Override protected void onDestroy() {
        frameHandler.removeCallbacks(pollInstall);
        if (installing) cancelInstall();
        stopRefreshMonitoring();
        closeGuestKeyboard(); releaseInputs();
        disableFastCursor();
        if (running) { try { NativeBridge.nativeStop(); } catch(Throwable ignored) {} }
        super.onDestroy();
        worker.shutdown();
    }

    private void configureInstallerToolkit() {
        if(!NativeBridge.available()) return;
        // A theme-only Activity recreation shares the already validated native installer.
        if(NativeBridge.installerAvailable()){
            runOnUiThread(()->detail.setText(getString(R.string.toolkit_verified)));
            return;
        }
        File apk=new File(getApplicationInfo().sourceDir);
        File toolkit=new File(getFilesDir(),"installer-toolkit-"+apk.lastModified()+"-"+apk.length());
        File stage=new File(getFilesDir(),"toolkit-"+UUID.randomUUID());
        try {
            if(!toolkit.isDirectory()) {
                InputStream asset;
                try { asset=getAssets().open("neo98-installer.zip"); }
                catch(FileNotFoundException absent) { return; }
                try(InputStream in=asset) {
                    GuestImport.extractToolkit(in,stage,(count,bytes)->runOnUiThread(()->detail.setText(getString(R.string.preparing_toolkit)+bytes/(1024*1024)+getString(R.string.mib))));
                }
                if(!stage.renameTo(toolkit)) throw new IOException(getString(R.string.prepare_toolkit_error));
            }
            runOnUiThread(()->detail.setText(getString(R.string.checking_qemu)));
            if(!NativeBridge.nativeConfigureInstaller(toolkit.getAbsolutePath(),getApplicationInfo().nativeLibraryDir)) {
                String message=localizedStatus(IsoImport.redact(NativeBridge.nativeInstallStatus()));
                if(!message.isEmpty()) runOnUiThread(()->detail.setText(message));
            } else {
                runOnUiThread(()->detail.setText(localizedStatus(IsoImport.redact(NativeBridge.nativeInstallStatus()))));
                File[] old=getFilesDir().listFiles((d,n)->n.startsWith("installer-toolkit-") && !n.equals(toolkit.getName()));
                if(old!=null) for(File prior:old) try { GuestImport.deleteTree(prior); } catch(IOException ignored) {}
            }
        } catch(Throwable e) {
            runOnUiThread(()->detail.setText(getString(R.string.installer_unavailable)+IsoImport.redact(e.toString())));
        } finally {
            try { if(stage.exists()) GuestImport.deleteTree(stage); } catch(IOException ignored) {}
        }
    }

    private void restoreAndScan() {
        busy = true; preflighting=true; refresh();
        worker.execute(() -> {
            String error = null;
            try {
                driveStore.recover();
                executables = scanAllExecutables();
                File[] orphanStages = getFilesDir().listFiles((d,n)->n.matches("((import|setup|toolkit)-[0-9a-fA-F-]{36}|setup-[0-9a-fA-F]{8})(\\.registry)?"));
                if (orphanStages != null) for (File orphan : orphanStages) GuestImport.deleteTree(orphan);
                configureInstallerToolkit();
            } catch (Exception e) { error = e.toString(); }
            final String finalError=error;
            runOnUiThread(() -> {
                if (finalError != null) detail.setText(finalError);
                setupHelp.setText(NativeBridge.installerAvailable() ?
                    getString(R.string.setup_help) :
                    getString(R.string.setup_unavailable_short));
                busy=false; preflighting=false; refresh();
            });
        });
    }

    private void refresh() {
        updateScreenFlag();
        updateSections();
        appearanceButton.setEnabled(!busy);
        if(guestBack!=null)guestBack.setEnabled(busy||controlEditor!=null);
        languageButton.setEnabled(!busy);
        if(pendingThemeUpdate&&!busy&&controlEditor==null){pendingThemeUpdate=false; frameHandler.post(this::recreate);}
        if(cpuButton!=null)cpuButton.setEnabled(!busy && fexAvailable);
        if(networkButton!=null)networkButton.setEnabled(!busy||running);
        updateNetworkUi();
        boolean shared=sharedAvailable();
        sharedButton.setEnabled(!busy);
        sharedRefreshButton.setEnabled(!busy&&sharedUri!=null&&SharedDownloads.hasReadGrant(getContentResolver(),sharedUri));
        sharedDisconnectButton.setEnabled(!busy&&sharedUri!=null);
        sharedState.setText(shared?getString(R.string.shared_connected):
            sharedUri!=null?getString(R.string.shared_missing):getString(R.string.shared_not_connected));
        importButton.setEnabled(!busy); gameImportButton.setEnabled(!busy && desktopExecutable()!=null);
        isoButton.setEnabled(!busy);
        productKey.setEnabled(!busy && NativeBridge.installerAvailable());
        installButton.setEnabled(!busy && selectedIso!=null && NativeBridge.installerAvailable());
        cancelInstallButton.setVisibility(installing?View.VISIBLE:View.GONE);
        installProgress.setVisibility(installing?View.VISIBLE:View.GONE);
        smokeButton.setEnabled(!busy && NativeBridge.available());
        gpuSmokeButton.setEnabled(!busy && NativeBridge.available());
        d3dProbeButton.setEnabled(!busy && NativeBridge.available() && desktopExecutable()!=null); graphicsProbeButton.setEnabled(!busy && NativeBridge.available() && desktopExecutable()!=null);
        networkProbeButton.setEnabled(!busy && NativeBridge.available() && desktopExecutable()!=null);
        lanProbeButton.setEnabled(!busy && NativeBridge.available() && desktopExecutable()!=null);
        if(!fullscreenDesktop) controls.setVisibility(running?View.VISIBLE:View.GONE);
        chooseButton.setEnabled(!busy && !executables.isEmpty());
        desktopButton.setEnabled(!busy && NativeBridge.available() && desktopExecutable()!=null);
        safeDesktopButton.setEnabled(desktopButton.isEnabled());
        boolean valid = selected != null && executables.contains(selected);
        profileButton.setEnabled(!busy && valid);
        editLayoutButton.setEnabled(!busy && valid);
        profileButton.setText(valid?getString(R.string.input_profile_prefix)+profileLabel(profileFor(selected)):getString(R.string.select_profile));
        mouseButton.setText(getString(R.string.controls_prefix)+profileLabel(runProfile));
        launchButton.setEnabled(!busy && valid && NativeBridge.available()); fullscreenLaunchButton.setEnabled(!busy && valid && NativeBridge.available());
        if (valid) selection.setText(guestPath(selected));
        else selection.setText(GuestImport.isPreparedTree(drive) ? executables.size()+getString(R.string.exe_found) : getString(R.string.no_drive));
    }

    private void showLanIp(){
        String raw=null;
        boolean unsupported=false;
        try{
            if(NativeBridge.available())raw=NativeBridge.nativeLanInfo();
            else unsupported=true;
        }catch(LinkageError | RuntimeException e){unsupported=true;}
        final LanInfo info=LanInfo.parse(raw);
        MaterialAlertDialogBuilder dialog=new MaterialAlertDialogBuilder(this).setTitle(R.string.lan_ip_title);
        if(info==null){
            boolean missing=!unsupported&&(raw==null||raw.isEmpty());
            dialog.setMessage(getString(missing?R.string.lan_ip_missing:R.string.lan_ip_unavailable)+"\n\n"
                +getString(R.string.lan_loopback)+"\n"+getString(R.string.lan_restart))
                .setPositiveButton(android.R.string.ok,null);
        }else{
            String message=getString(R.string.lan_ip_peer,info.ip)+"\n"
                +getString(running?R.string.lan_ip_session:R.string.lan_ip_current,info.details())+"\n\n"
                +getString(R.string.lan_same_network)+"\n"+getString(R.string.lan_loopback)+"\n"+getString(R.string.lan_restart);
            dialog.setMessage(message).setPositiveButton(R.string.lan_copy,(d,w)->{
                android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                if(clipboard!=null){
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.lan_ip_title),info.ip));
                    Toast.makeText(this,R.string.lan_copied,Toast.LENGTH_SHORT).show();
                }
            }).setNegativeButton(android.R.string.ok,null);
        }
        dialog.show();
    }

    private void updateNetworkUi(){
        if(networkButton!=null)networkButton.setText(getString(wanPreferred?R.string.network_on:R.string.network_off));
        if(guestNetworkButton!=null){
            guestNetworkButton.setText(getString(R.string.network_session,
                getString(wanSessionAllowed?R.string.network_allowed:R.string.network_blocked),
                getString(wanPreferred?R.string.network_allowed:R.string.network_blocked)));
            guestNetworkButton.setEnabled(running);
        }
    }
    private void setNetworkPreference(boolean enabled){
        wanPreferred=enabled;
        getPreferences(MODE_PRIVATE).edit().putBoolean("guest_network_enabled",enabled).apply();
        updateNetworkUi();
    }
    private void toggleGuestNetwork(){
        if(busy&&!running)return;
        if(wanPreferred){
            setNetworkPreference(false);
            if(running&&wanSessionAllowed)
                Toast.makeText(this,R.string.network_restart_disable,Toast.LENGTH_LONG).show();
            return;
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.network_enable_title)
            .setMessage(R.string.network_warning)
            .setPositiveButton(R.string.network_enable,(d,w)->setNetworkPreference(true))
            .setNegativeButton(R.string.cancel,null).show();
    }

    private String cpuLabel(){return cpuFex?getString(R.string.cpu_fex):getString(R.string.cpu_unicorn);}
    private void chooseCpu(){
        if(busy||!fexAvailable)return;
        final String[] choices={getString(R.string.unicorn_choice),getString(R.string.fex_choice)};
        new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.cpu_engine))
            .setSingleChoiceItems(choices,cpuFex?1:0,(dialog,i)->{
                dialog.dismiss(); final boolean requested=i==1;
                if(requested==cpuFex)return;
                if(NativeBridge.nativeSelectCpu(requested)){
                    cpuFex=requested;
                    getPreferences(MODE_PRIVATE).edit().putBoolean("cpu_fex",cpuFex).apply();
                    cpuButton.setText(cpuLabel()); detail.setText(getString(R.string.cpu_selected));
                } else {
                    new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.restart_neo98))
                        .setMessage(getString(R.string.cpu_restart_help))
                        .setPositiveButton(getString(R.string.save_close),(d,w)->{
                            getPreferences(MODE_PRIVATE).edit().putBoolean("cpu_fex",requested).commit();
                            finishAndRemoveTask(); android.os.Process.killProcess(android.os.Process.myPid());
                        }).setNegativeButton(getString(R.string.cancel),null).show();
                }
            }).setNegativeButton(getString(R.string.cancel),null).show();
    }
    private void cpuSmoke() {
        if (busy || !NativeBridge.available()) return;
        busy=true; refresh(); detail.setText(getString(R.string.executing_cpu));
        worker.execute(()->{
            String result;
            try {
                int code=NativeBridge.nativeCpuSmoke();
                result=getString(R.string.cpu_returned)+code+".\n"+localizedStatus(NativeBridge.nativeStatus());
            } catch(Throwable e) { result=getString(R.string.cpu_failed)+e; }
            final String message=result;
            runOnUiThread(()->{ detail.setText(message); busy=false; refresh(); });
        });
    }

    private void gpuSmoke() {
        if(busy || !NativeBridge.available()) return;
        busy=true; refresh(); detail.setText(getString(R.string.testing_vulkan));
        worker.execute(()->{
            String result;
            try {
                int code=NativeBridge.nativeGpuSmoke();
                result=(code==0?getString(R.string.vulkan_passed):getString(R.string.vulkan_failed)+code+").")+"\n"+localizedStatus(NativeBridge.nativeStatus());
            } catch(Throwable e) { result=getString(R.string.vulkan_unavailable)+e; }
            final String message=result;
            runOnUiThread(()->{detail.setText(message);busy=false;refresh();});
        });
    }

    private void chooseGraphicsProbe() {
        if(busy || desktopExecutable()==null) return;
        final String[] labels={getString(R.string.directdraw_memory),"Direct3D 5 HAL","Direct3D 6 HAL","Direct3D 7 HAL (DX7+)","Direct3D 8 HAL (DX8+)","Direct3D 9 HAL (DX9+)","OpenGL 1.1 ICD",getString(R.string.gdi_test),getString(R.string.game_controls_test)};
        final String[] probes={"DDRAWVID.EXE","D3D5HAL.EXE","D3D6HAL.EXE","D3D7HAL.EXE","D3D8HAL.EXE","D3D9HAL.EXE","GL11ICD.EXE","GDIHAL.EXE","INPUTPAD.EXE"};
        new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.graphics_diagnostics)).setItems(labels,(dialog,i)->{
            if(i==2)runDirect3DTest();else {if("INPUTPAD.EXE".equals(probes[i])&&!getPreferences(MODE_PRIVATE).contains(profilePreference("NEO98GPU/INPUTPAD.EXE")))saveProfile("NEO98GPU/INPUTPAD.EXE",InputProfile.WASD);runGraphicsProbe(probes[i],"probes/"+probes[i]);}
        }).setNegativeButton(getString(R.string.cancel),null).show();
    }
    private void runDirect3DTest() { runGraphicsProbe("D3D6HAL.EXE","D3D6HAL.EXE"); }
    private void runGraphicsProbe(String name,String asset) {
        if(busy || desktopExecutable()==null) return;
        final boolean networkProbe="NETCHECK.EXE".equals(name);
        if(networkProbe&&!wanPreferred){Toast.makeText(this,R.string.network_test_off,Toast.LENGTH_LONG).show();return;}
        final String path="NEO98GPU/"+name;
        File test=new File(drive,path), dir=test.getParentFile();
        try {
            if(!test.getCanonicalPath().startsWith(drive.getCanonicalPath()+File.separator))
                throw new IOException(getString(R.string.diagnostic_outside));
            if(!dir.isDirectory() && !dir.mkdirs()) throw new IOException(getString(R.string.diagnostic_folder));
            byte[] code;
            try(InputStream in=getAssets().open(asset); ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
                byte[] buf=new byte[8192]; int n;
                while((n=in.read(buf))!=-1) { bytes.write(buf,0,n); if(bytes.size()>1024*1024) throw new IOException(getString(R.string.diagnostic_large)); }
                code=bytes.toByteArray();
            }
            if(test.exists()) {
                if(test.length()!=code.length) throw new IOException(getString(R.string.diagnostic_different));
                try(InputStream in=new FileInputStream(test)) {
                    for(byte value:code) if(in.read()!=(value&255)) throw new IOException(getString(R.string.diagnostic_different));
                }
            } else {
                File pending=File.createTempFile("PROBE-",".tmp",dir);
                try {
                    try(OutputStream out=new FileOutputStream(pending)){out.write(code);}
                    if(test.exists() || !pending.renameTo(test)) throw new IOException(getString(R.string.diagnostic_install));
                } finally { if(pending.exists()) pending.delete(); }
            }
            executables=scanAllExecutables();
            launchExecutable(path,true,!networkProbe);
        } catch(IOException e) { detail.setText(getString(R.string.graphics_unavailable)+e.getMessage()); }
    }

    private void pickIso() {
        Intent request=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        request.addCategory(Intent.CATEGORY_OPENABLE);
        request.setType("*/*");
        startActivityForResult(request,PICK_ISO);
    }

    private void cancelInstall() {
        if(!installing) return;
        cancelRequested.set(true);
        detail.setText(getString(R.string.canceling_install));
        if(backendInstalling) {
            try { NativeBridge.nativeCancelInstall(); } catch(Throwable ignored) {}
        }
    }

    private void startInstall() {
        if(busy || selectedIso==null || !NativeBridge.installerAvailable()) return;
        final String key=IsoImport.normalizeKey(productKey.getText());
        if(key==null) {
            productKey.setError(getString(R.string.enter_key));
            return;
        }
        productKey.setText("");
        productKey.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        if(keyboard!=null) keyboard.hideSoftInputFromWindow(productKey.getWindowToken(),0);
        final Uri source=selectedIso;
        busy=true; installing=true; backendInstalling=false; cancelRequested.set(false); refresh();
        detail.setText(getString(R.string.copying_iso_private));
        frameHandler.postDelayed(pollInstall,500);
        worker.execute(()->{
            File stage=new File(getFilesDir(),"setup-"+UUID.randomUUID().toString().substring(0,8));

            File dest=new File(stage,"drive_c");
            File iso=new File(stage,"setup.iso");
            File logDir=new File(stage,"o");
            boolean promoted=false;
            String error=null;
            try {
                if(!stage.mkdirs() || !logDir.mkdirs()) throw new IOException(getString(R.string.staging_failed));
                InputStream in=getContentResolver().openInputStream(source);
                if(in==null) throw new IOException(getString(R.string.open_iso_failed));
                IsoImport.copy(in,iso,cancelRequested,(bytes)->runOnUiThread(()->{
                    if(!cancelRequested.get()) detail.setText(getString(R.string.copying_iso)+bytes/(1024*1024)+getString(R.string.mib));
                }));
                if(cancelRequested.get()) throw new InterruptedIOException(getString(R.string.installation_canceled));
                backendInstalling=true;
                if(cancelRequested.get()) throw new InterruptedIOException(getString(R.string.installation_canceled));
                int result=NativeBridge.nativeInstall(iso.getAbsolutePath(),dest.getAbsolutePath(),key,logDir.getAbsolutePath());
                backendInstalling=false;
                if(cancelRequested.get()) throw new InterruptedIOException(getString(R.string.installation_canceled));
                if(result!=0) throw new IOException(getString(R.string.installer_returned)+result+". "+localizedStatus(IsoImport.redact(NativeBridge.nativeInstallStatus())));
                if(!GuestImport.isPreparedTree(dest)) throw new IOException(getString(R.string.installer_no_drive));
                List<String> installed=GuestImport.listExecutables(dest);
                if(installed.isEmpty()) throw new IOException(getString(R.string.installer_no_exe));
                File newJournal=new File(stage,"drive_c.registry");
                if(!newJournal.isFile()) throw new IOException(getString(R.string.installer_no_registry));
                driveStore.promote(dest,newJournal);
                promoted=true;
                executables=scanAllExecutables();
                selected=null;
                getPreferences(MODE_PRIVATE).edit().remove("exe").apply();
            } catch(Throwable e) { error=IsoImport.redact(e.toString()); }
            finally {
                backendInstalling=false;
                try { if(stage.exists()) GuestImport.deleteTree(stage); } catch(IOException e) { if(error==null) error=getString(R.string.installer_cleanup)+IsoImport.redact(e.toString()); }

            }
            final String message=error;
            final boolean installed=promoted;
            runOnUiThread(()->{
                busy=false; installing=false; backendInstalling=false;
                frameHandler.removeCallbacks(pollInstall); refresh();
                if(installed) detail.setText(getString(R.string.setup_completed)+executables.size()+getString(R.string.guest_exe_available)+(message==null?"":"\n"+message));
                else detail.setText((cancelRequested.get()?getString(R.string.installation_canceled_dot):getString(R.string.installation_failed))+getString(R.string.retained)+(message==null?"":"\n"+message));
            });
        });
    }

    private void pickGame() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        startActivityForResult(i,PICK_GAME);
    }

    private void importGame(Uri uri) {
        busy=true;refresh();detail.setText(getString(R.string.importing_game));
        worker.execute(()->{
            File stage=new File(getFilesDir(),"import-"+UUID.randomUUID());
            String msg;
            try {
                String name=null;
                try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
                    if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);
                }
                try(InputStream in=getContentResolver().openInputStream(uri)) {
                    if(in==null)throw new IOException(getString(R.string.open_document_failed));
                    File game=GameImport.install(in,name,drive,stage,(count,bytes)->runOnUiThread(()->detail.setText(getString(R.string.importing)+bytes/(1024*1024)+getString(R.string.mib))));
                    executables=scanAllExecutables();
                    List<String> programs=GuestImport.listExecutables(game);
                    if(programs.size()==1){
                        selected=game.getAbsolutePath().substring(drive.getAbsolutePath().length()+1).replace((char)92,'/')+"/"+programs.get(0);
                        getPreferences(MODE_PRIVATE).edit().putString("exe",selected).apply();
                    }
                    msg=getString(R.string.imported_game)+game.getName()+". "+programs.size()+getString(R.string.exe_select_run);
                }
            } catch(Exception e){msg=getString(R.string.game_import_failed)+e.getMessage();}
            final String result=msg;
            runOnUiThread(()->{busy=false;refresh();detail.setText(result);});
        });
    }

    private boolean sharedAvailable(){
        return sharedRoot!=null&&sharedRoot.isDirectory()&&SharedDownloads.hasReadGrant(getContentResolver(),sharedUri);
    }
    private List<String> scanAllExecutables() throws IOException {
        List<String> result=new ArrayList<>();
        if(GuestImport.isPreparedTree(drive))result.addAll(GuestImport.listExecutables(drive));
        if(sharedAvailable())for(String exe:GuestImport.listExecutables(sharedRoot))result.add("D:/"+exe);
        return result;
    }
    private boolean sharedExe(String exe){return exe!=null&&exe.startsWith("D:/");}
    private String guestPath(String exe){
        if(sharedExe(exe))return exe.replace('/','\\');
        return "C:\\"+exe.replace('/','\\');
    }
    private void pickSharedFolder(){
        if(busy)return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        intent.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
            Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload"));
        startActivityForResult(intent,PICK_SHARED);
    }
    private void syncSharedFolder(Uri uri,boolean newGrant){
        if(uri==null||busy)return;
        if(!SharedDownloads.hasReadGrant(getContentResolver(),uri)){
            detail.setText(getString(R.string.shared_missing));return;
        }
        final Uri previous=sharedUri;
        busy=true;refresh();detail.setText(getString(R.string.shared_syncing));
        worker.execute(()->{
            String result;
            try{
                SharedDownloads.sync(getContentResolver(),uri,sharedRoot,(count,bytes)->
                    runOnUiThread(()->detail.setText(getString(R.string.shared_syncing)+" "+count+" / "+bytes/(1024*1024)+getString(R.string.mib))));
                sharedUri=uri;
                getPreferences(MODE_PRIVATE).edit().putString("shared_download_tree",uri.toString()).commit();
                if(previous!=null&&!previous.equals(uri))try{getContentResolver().releasePersistableUriPermission(previous,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
                executables=scanAllExecutables();
                result=getString(R.string.shared_connected);
            }catch(Exception e){
                if(newGrant&&(previous==null||!previous.equals(uri)))try{getContentResolver().releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
                result=getString(R.string.shared_error)+e.getMessage();
            }
            final String message=result;
            runOnUiThread(()->{busy=false;refresh();detail.setText(message);});
        });
    }
    private void disconnectSharedFolder(){
        if(busy||sharedUri==null)return;
        Uri old=sharedUri;sharedUri=null;
        getPreferences(MODE_PRIVATE).edit().remove("shared_download_tree").commit();
        try{getContentResolver().releasePersistableUriPermission(old,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        busy=true;refresh();
        worker.execute(()->{
            try{if(sharedRoot.exists())GuestImport.deleteTree(sharedRoot);executables=scanAllExecutables();}
            catch(IOException ignored){}
            runOnUiThread(()->{busy=false;refresh();detail.setText(getString(R.string.shared_not_connected));});
        });
    }

    private void pickZip() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, PICK_ZIP);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (busy) return;
        if(request==PICK_SHARED){
            Uri uri=data.getData();
            try{
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                syncSharedFolder(uri,true);
            }catch(Exception e){detail.setText(getString(R.string.shared_error)+e.getMessage());}
            return;
        }
        if(request==PICK_ISO) {
            selectedIso=data.getData();
            String name=getString(R.string.iso_document_selected);
            try(android.database.Cursor cursor=getContentResolver().query(selectedIso,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
                if(cursor!=null && cursor.moveToFirst()) name=cursor.getString(0);
            } catch(Exception ignored) {}
            isoLabel.setText(name);
            refresh();
        } else if(request==PICK_ZIP) importZip(data.getData()); else if(request==PICK_GAME) importGame(data.getData());
    }

    private void importZip(Uri uri) {
        busy=true; refresh(); detail.setText(getString(R.string.importing_zip)); preview.setVisibility(View.GONE);
        worker.execute(() -> {
            File stage = new File(getFilesDir(), "import-" + UUID.randomUUID());

            String error=null;
            boolean promoted=false;
            try {
                InputStream in=getContentResolver().openInputStream(uri);
                if (in==null) throw new IOException(getString(R.string.open_document_failed));
                File imported;
                try (InputStream source = in) {
                    imported = GuestImport.extract(source, stage, (count,bytes) -> runOnUiThread(
                        () -> detail.setText(getString(R.string.importing) + count + getString(R.string.entries) + bytes/(1024*1024)+getString(R.string.mib))));
                }
                if(!GuestImport.isPreparedTree(imported)) throw new IOException(getString(R.string.missing_index));
                List<String> newlyFound = GuestImport.listExecutables(imported);
                if (newlyFound.isEmpty()) throw new IOException(getString(R.string.no_guest_exe));
                File importedJournal=DriveStore.findArchivedJournal(stage,imported);
                driveStore.promote(imported,importedJournal);
                promoted=true;
                executables=scanAllExecutables();
                selected=null;
                getPreferences(MODE_PRIVATE).edit().remove("exe").apply();
            } catch (Exception e) { error=e.toString(); }
            finally {
                try { if (stage.exists()) GuestImport.deleteTree(stage); } catch (Exception e) { if (error==null) error=getString(R.string.cleanup)+e; }
                try { File orphanJournal=new File(getFilesDir(),stage.getName()+".registry"); if(orphanJournal.exists()) GuestImport.deleteTree(orphanJournal); } catch(IOException ignored) {}
            }
            final String msg=error;
            final boolean ok=promoted;
            runOnUiThread(() -> {
                busy=false; refresh();
                detail.setText((ok ? getString(R.string.imported)+executables.size()+getString(R.string.exe_files) : getString(R.string.import_failed))+(msg==null?"":"\n"+msg));
            });
        });
    }

    private void chooseExecutable() {
        if (executables.isEmpty()) return;
        final ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>(executables));
        LinearLayout container=new LinearLayout(this); container.setOrientation(LinearLayout.VERTICAL);
        EditText query=new TextInputEditText(this); query.setSingleLine(true); query.setHint(getString(R.string.search_exe)); container.addView(query);
        ListView list=new ListView(this); list.setAdapter(adapter); container.addView(list,new LinearLayout.LayoutParams(-1,dp(320)));
        query.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {
                String needle=s.toString().trim().toLowerCase(Locale.ROOT).replace((char)92,'/');
                adapter.setNotifyOnChange(false);
                adapter.clear();
                for(String item:executables)
                    if(item.toLowerCase(Locale.ROOT).contains(needle)) adapter.add(item);
                adapter.notifyDataSetChanged();
            }
            public void afterTextChanged(android.text.Editable s) {}
        });
        AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.guest_executable)).setView(container).setNegativeButton(getString(R.string.cancel),null).create();
        list.setOnItemClickListener((p,v,pos,id)->{
            selected=adapter.getItem(pos); getPreferences(MODE_PRIVATE).edit().putString("exe",selected).apply(); refresh(); dialog.dismiss();
        });
        dialog.show();
    }

    private boolean guestKeyboardVisible(){
        return guestKeyboard!=null&&guestKeyboard.getVisibility()==View.VISIBLE;
    }
    private void sendGuestKey(int vk,int character,boolean down){
        if(!running)return;
        try { NativeBridge.nativeKey(vk,character,down); }
        catch(Throwable e){detail.setText(getString(R.string.keyboard_unavailable)+e);}
    }
    private void openGuestKeyboard(){
        if(!running||guestKeyboardVisible())return;
        releaseInputs();
        // Hide only the Android controls, leaving the guest surface and focus alone.
        if(fullscreenDesktop){
            controls.setVisibility(View.GONE);
            preview.setCursorPermitted(true);
            if(gameOverlay!=null)gameOverlay.setVisibility(View.GONE);
            immersive(true);
        }
        ViewGroup stage=fullscreenDesktop?desktopStage:homeStage;
        if(guestKeyboard.getParent()!=stage){
            if(guestKeyboard.getParent()!=null)((ViewGroup)guestKeyboard.getParent()).removeView(guestKeyboard);
            stage.addView(guestKeyboard,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        }
        guestKeyboard.bringToFront();
        guestKeyboard.setVisibility(View.VISIBLE);
        guestKeyboard.requestApplyInsets();
    }
    private void closeGuestKeyboard(){
        if(guestKeyboard==null)return;
        guestKeyboard.releaseAll();
        guestKeyboard.setVisibility(View.GONE);
        if(gameOverlay!=null&&running)
            gameOverlay.setVisibility(controls.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
    }

    private void disableFastCursor(){
        if(fastCursor){
            fastCursor=false;
            try { NativeBridge.nativeSetFastCursorEnabled(false); }
            catch(LinkageError | RuntimeException e){cursorBridgeFailed=true;}
        }
        if(preview!=null)preview.clearCursor();
    }

    private void updateFastCursor(){
        boolean want=running&&runProfile==InputProfile.CURSOR;
        if(!want){disableFastCursor();return;}
        if(cursorBridgeFailed||fastCursor)return;
        preview.clearCursor();
        try { NativeBridge.nativeSetFastCursorEnabled(true); fastCursor=true; }
        catch(LinkageError | RuntimeException e){cursorBridgeFailed=true;preview.clearCursor();}
    }

    private void updatePerformanceButton(){
        if(performanceButton!=null)performanceButton.setText(getString(performanceEnabled?R.string.performance_hide:R.string.performance_show));
    }
    private void resetPerformance(){
        performanceSampler.reset();performanceCallbacks=performanceCopies=0;
        if(performanceOverlay!=null)performanceOverlay.setVisibility(View.GONE);
    }
    private String performanceValue(double value){
        return Double.isNaN(value)||Double.isInfinite(value)||value<0?getString(R.string.performance_na):
            String.format(getResources().getConfiguration().getLocales().get(0),"%.1f",value);
    }
    private String performancePercent(double value){
        return Double.isNaN(value)||Double.isInfinite(value)||value<0?getString(R.string.performance_na):performanceValue(value)+"%";
    }
    private void updatePerformance(long now){
        if(!running||!visible||!performanceEnabled||!performanceSampler.due(now))return;
        long[] stats=null;
        if(!performanceBridgeFailed)try{stats=NativeBridge.nativePerformanceStats();}
        catch(LinkageError e){performanceBridgeFailed=true;android.util.Log.w("Neo98Perf","native stats unavailable");}
        catch(RuntimeException ignored){}
        PerformanceSampler.Sample s=performanceSampler.sample(now,performanceCallbacks,performanceCopies,preview.guestDrawCount(),stats);
        String text=getString(R.string.performance_guest,performanceValue(s.guest))+"\n"
            +getString(R.string.performance_producer,performanceValue(s.producer),performanceValue(s.producerIntervalMs))+"\n"
            +getString(R.string.performance_android,performanceValue(s.draws),performanceValue(s.copies))+"\n"
            +getString(R.string.performance_hz,performanceValue(s.callbacks),performanceValue(refreshDetector.reported()>0?refreshDetector.reported():Double.NaN))+"\n"
            +getString(R.string.performance_cpu_gpu,performancePercent(s.cpuPercent),performancePercent(s.gpuPercent));
        if(!text.contentEquals(performanceOverlay.getText()))performanceOverlay.setText(text);
        if(frameWidth>0)performanceOverlay.setVisibility(View.VISIBLE);
    }

    private void showFrameIfNew() {
        try {
            long info=NativeBridge.nativeFrameInfo();
            if(info==0 || info==frameStamp) return;
            int w=(int)((info>>>16)&0xffff), h=(int)(info&0xffff);
            if(w<=0 || h<=0 || (long)w*h>16777216L) return;
            boolean firstFrame=frameWidth==0;
            boolean newBitmap=liveFrame==null || liveFrame.getWidth()!=w || liveFrame.getHeight()!=h;
            Bitmap frame=newBitmap?Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888):liveFrame;
            if(livePixels==null || livePixels.length!=w*h)livePixels=new int[w*h];
            long copied=NativeBridge.nativeCopyPixels(livePixels,w,h,frameStamp);
            if(copied==0) return;
            frame.setPixels(livePixels,0,w,0,0,w,h);
            frameStamp=copied; frameWidth=w; frameHeight=h;
            if(performanceEnabled)performanceCopies++;
            if(newBitmap) { liveFrame=frame; preview.setImageBitmap(frame); }
            preview.invalidate(); preview.setVisibility(View.VISIBLE);
            if(firstFrame && !fullscreenDesktop) scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        } catch(RuntimeException | LinkageError ignored) {}
    }

    private static boolean isExplorer(String exe){
        return exe!=null && "WINDOWS/EXPLORER.EXE".equalsIgnoreCase(exe);
    }
    private String profilePreference(String exe){return "input_profile:"+exe.toLowerCase(Locale.ROOT);}
    private String layoutPreference(String exe){return "custom_layout:"+exe.toLowerCase(Locale.ROOT);}
    private ControlLayout savedLayout(String exe){
        return exe==null?null:ControlLayout.parse(getPreferences(MODE_PRIVATE).getString(layoutPreference(exe),null));
    }
    private ControlLayout layoutFor(String exe,InputProfile profile){
        if(profile==InputProfile.CUSTOM){
            ControlLayout saved=savedLayout(exe);
            if(saved!=null)return saved;
        }
        return ControlLayout.defaults(profile);
    }
    private void openControlEditor(boolean active){
        if(controlEditor!=null||active&&!running||!active&&(busy||selected==null||!executables.contains(selected)))return;
        String exe=active?activeExe:selected;
        if(exe==null)return;
        InputProfile profile=active?runProfile:profileFor(exe);
        ControlLayout initial=savedLayout(exe);
        if(initial==null)initial=ControlLayout.defaults(profile==InputProfile.ARROWS?InputProfile.ARROWS:InputProfile.WASD);
        editorExe=exe;editorRunning=active;
        editorReturnWindowed=active&&!fullscreenDesktop;
        editorPreviousMenu=active&&controls.getVisibility()==View.VISIBLE;
        FrameLayout stage;
        if(active){
            closeGuestKeyboard();releaseInputs();
            if(!fullscreenDesktop)enterDesktopFullscreen();
            controls.setVisibility(View.GONE);
            if(gameOverlay!=null)gameOverlay.setVisibility(View.GONE);
            preview.setCursorPermitted(false);
            stage=desktopStage;
        }else{
            editorOrientation=getRequestedOrientation();
            launcherEditorStage=new FrameLayout(this);
            launcherEditorStage.setBackgroundColor(Color.rgb(34,40,48));
            stage=launcherEditorStage;
        }
        controlEditor=new GameControlEditorView(this,initial,new GameControlEditorView.Listener(){
            public void save(ControlLayout layout){closeControlEditor(layout);}
            public void cancel(){closeControlEditor(null);}
        });
        stage.addView(controlEditor,new FrameLayout.LayoutParams(-1,-1));
        if(!active){
            setContentView(stage);
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
        immersive(true);
        controlEditor.requestApplyInsets();
        guestBack.setEnabled(true);
    }
    private void abandonControlEditor(){
        if(controlEditor!=null&&controlEditor.getParent()!=null)
            ((ViewGroup)controlEditor.getParent()).removeView(controlEditor);
        controlEditor=null;editorExe=null;launcherEditorStage=null;
    }
    private void closeControlEditor(ControlLayout save){
        if(controlEditor==null)return;
        String exe=editorExe;
        boolean active=editorRunning,restoreWindowed=editorReturnWindowed,restoreMenu=editorPreviousMenu;
        abandonControlEditor();
        if(save!=null&&exe!=null){
            getPreferences(MODE_PRIVATE).edit()
                .putString(layoutPreference(exe),save.serialize())
                .putString(profilePreference(exe),InputProfile.CUSTOM.name()).apply();
        }
        if(active&&running&&exe!=null&&exe.equals(activeExe)){
            if(save!=null){
                runProfile=InputProfile.CUSTOM;
                updateFastCursor();
                controls.setVisibility(View.GONE);
                preview.setCursorPermitted(true);
                updateGameOverlay();
            }else if(restoreWindowed){
                leaveDesktopFullscreen(true);
            }else{
                controls.setVisibility(restoreMenu?View.VISIBLE:View.GONE);
                preview.setCursorPermitted(!restoreMenu);
                updateGameOverlay();
            }
        }else if(!active){
            setContentView(homeStage);immersive(false);
            setRequestedOrientation(editorOrientation);
        }
        refresh();
    }

    private InputProfile profileFor(String exe){
        if(exe==null)return InputProfile.DESKTOP;
        return InputProfile.parse(getPreferences(MODE_PRIVATE).getString(profilePreference(exe),null),isExplorer(exe)?InputProfile.DESKTOP:InputProfile.DIRECT);
    }
    private void saveProfile(String exe,InputProfile p){
        if(exe!=null)
            getPreferences(MODE_PRIVATE).edit().putString(profilePreference(exe),p.name()).apply();
    }
    private void chooseInputProfile(boolean active){
        if(active&&!running || !active&&(busy||selected==null))return;
        String exe=active?activeExe:selected;
        final InputProfile[] profiles=InputProfile.values();
        final String[] labels=new String[profiles.length];
        for(int i=0;i<profiles.length;i++)labels[i]=profileLabel(profiles[i]);
        InputProfile current=active?runProfile:profileFor(exe);
        new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.input_profile))
            .setSingleChoiceItems(labels,current.ordinal(),(dialog,index)->{
                dialog.dismiss();InputProfile next=profiles[index];saveProfile(exe,next);
                if(active){
                    releaseInputs();runProfile=next;updateFastCursor();mouseButton.setText(getString(R.string.controls_prefix)+profileLabel(next));
                    if(next.overlay()&&!fullscreenDesktop)enterDesktopFullscreen();
                    else updateGameOverlay();
                } else refresh();
            }).setNegativeButton(getString(R.string.cancel),null).show();
    }
    private void sendRelative(int dx,int dy,int mask){
        if(running)try{NativeBridge.nativeRelativePointer(dx,dy,mask);}catch(Throwable ignored){}
    }
    private void sendHeldKey(int vk,boolean down){
        if(!running)return;
        int ch=vk>=65&&vk<=90?vk+32:vk==32||vk==13||vk==9||vk==27?vk:0;
        try{NativeBridge.nativeKey(vk,ch,down);}catch(Throwable ignored){}
    }
    private void releaseInputs(){
        gesturePointer.cancel();relativeTouch.cancel();
        if(guestKeyboard!=null)guestKeyboard.releaseAll();
        if(gameOverlay!=null)gameOverlay.releaseAll();
        if(overlayMouseButtons!=0){overlayMouseButtons=0;sendRelative(0,0,0);}
    }
    private void updateGameOverlay(){
        if(desktopStage==null)return;
        if(gameOverlay!=null){gameOverlay.releaseAll();desktopStage.removeView(gameOverlay);gameOverlay=null;}
        if(!runProfile.overlay())return;
        gameOverlay=new GameControlOverlay(this,layoutFor(activeExe,runProfile),new GameControlOverlay.Sink(){
            public void key(int vk,boolean down){sendHeldKey(vk,down);}
            public void pointerDown(int id,float x,float y){relativeTouch.down(id,x,y);}
            public void pointerMove(int id,float x,float y){
                if(frameWidth>0&&frameHeight>0)relativeTouch.move(id,x,y,guestScale());
            }
            public void pointerUp(int id){relativeTouch.up(id);}
            public void mouse(int mask,boolean down){
                if(down)overlayMouseButtons|=mask;else overlayMouseButtons&=~mask;
                sendRelative(0,0,overlayMouseButtons);
            }
        });
        desktopStage.addView(gameOverlay,1,new FrameLayout.LayoutParams(-1,-1));
        gameOverlay.setVisibility(controlEditor!=null||guestKeyboardVisible()||controls.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
    }
    private int[] map(float x,float y){
        return GuestInput.pointer(x,y,preview.getWidth(),preview.getHeight(),frameWidth,frameHeight);
    }
    private boolean onPhysicalMouse(MotionEvent e){
        if(controlEditor!=null)return true;
        if(!running||scrollMode||frameWidth<=0||frameHeight<=0||!e.isFromSource(InputDevice.SOURCE_MOUSE))return false;
        int[] point=map(e.getX(),e.getY());if(point==null)return false;
        int b=e.getButtonState(),mask=((b&MotionEvent.BUTTON_PRIMARY)!=0?1:0)|((b&MotionEvent.BUTTON_SECONDARY)!=0?2:0)|((b&MotionEvent.BUTTON_TERTIARY)!=0?4:0);
        try{
            NativeBridge.nativePointer(point[0],point[1],mask);
            if(e.getActionMasked()==MotionEvent.ACTION_SCROLL)NativeBridge.nativeWheel(Math.round(e.getAxisValue(MotionEvent.AXIS_VSCROLL)*120));
        }catch(Throwable ignored){}
        return true;
    }
    private float guestScale(){return Math.max(0.001f,Math.min((float)preview.getWidth()/frameWidth,(float)preview.getHeight()/frameHeight));}
    private void moveGesture(MotionEvent e){
        int first=gesturePointer.primary(), second=gesturePointer.secondary();
        int f=first<0?-1:e.findPointerIndex(first),q=second<0?-1:e.findPointerIndex(second);
        if(f<0&&q<0)return;
        float x=f<0?0:e.getX(f),y=f<0?0:e.getY(f);
        int[] point=f<0?new int[]{0,0}:map(x,y);
        if(point==null)return;
        gesturePointer.move(f<0?-1:first,point[0],point[1],x,y,q<0?-1:second,q<0?0:e.getX(q),q<0?0:e.getY(q),guestScale(),e.getEventTime());
    }
    private boolean onGuestPointer(MotionEvent e) {
        if(controlEditor!=null)return true;
        if(!running || scrollMode || frameWidth<=0 || frameHeight<=0) return false;
        if(e.isFromSource(InputDevice.SOURCE_MOUSE))return onPhysicalMouse(e);
        int action=e.getActionMasked(),index=e.getActionIndex();
        if(action==MotionEvent.ACTION_DOWN){
            preview.getParent().requestDisallowInterceptTouchEvent(true);
            if(runProfile.overlay())relativeTouch.down(e.getPointerId(index),e.getX(index),e.getY(index));
            else{
                int[] point=map(e.getX(index),e.getY(index));
                if(point!=null)gesturePointer.down(e.getPointerId(index),point[0],point[1],e.getX(index),e.getY(index),ViewConfiguration.get(this).getScaledTouchSlop(),guestScale(),e.getEventTime(),runProfile);
            }
            return true;
        }
        if(action==MotionEvent.ACTION_POINTER_DOWN){
            if(!runProfile.overlay()){
                int f=e.findPointerIndex(gesturePointer.primary());
                if(f>=0)gesturePointer.secondDown(e.getPointerId(index),e.getX(index),e.getY(index),e.getX(f),e.getY(f),e.getEventTime());
            }
            return true;
        }
        if(action==MotionEvent.ACTION_MOVE){
            if(runProfile.overlay()){
                int i=e.findPointerIndex(relativeTouch.primary());
                if(i>=0)relativeTouch.move(relativeTouch.primary(),e.getX(i),e.getY(i),guestScale());
            }else moveGesture(e);
            return true;
        }
        if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_POINTER_UP){
            int id=e.getPointerId(index);
            if(runProfile.overlay())relativeTouch.up(id);
            else{
                if(gesturePointer.secondary()>=0)moveGesture(e);
                int[] point=map(e.getX(index),e.getY(index));
                if(point!=null)gesturePointer.up(id,point[0],point[1],e.getX(index),e.getY(index),action==MotionEvent.ACTION_UP,e.getEventTime());
                else gesturePointer.cancel();
            }
            if(action==MotionEvent.ACTION_UP){preview.getParent().requestDisallowInterceptTouchEvent(false);preview.performClick();}
            return true;
        }
        if(action==MotionEvent.ACTION_CANCEL){
            gesturePointer.cancel();relativeTouch.cancel();preview.getParent().requestDisallowInterceptTouchEvent(false);
        }
        return true;
    }

    // Upstream LinuxHost::Session starts the original EXPLORER.EXE as the
    // shell when no command-line arguments are supplied. It is not a VM boot.
    private String desktopExecutable() {
        for(String path:executables)
            if("WINDOWS/EXPLORER.EXE".equalsIgnoreCase(path)) return path;
        return null;
    }

    private void launchDesktop() { launchDesktop(false); }
    private void launchDesktop(boolean safe) {
        String exe=desktopExecutable();
        if(!busy && exe!=null) launchExecutable(exe,true,false,safe);
    }

    private void launch() { launchExecutable(selected,false); }

    private void immersive(boolean enabled) {
        if(android.os.Build.VERSION.SDK_INT>=30) {
            android.view.WindowInsetsController controller=getWindow().getInsetsController();
            if(controller!=null) {
                controller.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if(enabled){
                    controller.hide(android.view.WindowInsets.Type.statusBars());
                    controller.show(android.view.WindowInsets.Type.navigationBars());
                    getWindow().setNavigationBarColor(Color.TRANSPARENT);
                    getWindow().setNavigationBarContrastEnforced(false);
                    controller.setSystemBarsAppearance(0,WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                } else {
                    controller.show(android.view.WindowInsets.Type.systemBars());
                    getWindow().setNavigationBarColor(surface());
                    getWindow().setNavigationBarContrastEnforced(true);
                    applySystemBarAppearance();
                }
            }
        } else getWindow().getDecorView().setSystemUiVisibility(enabled ?
            View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE : 0);
        if(!enabled)applySystemBarAppearance();
    }

    private void toggleDesktopControls() {
        if(!fullscreenDesktop) return;
        boolean show=controls.getVisibility()!=View.VISIBLE;
        if(show)releaseInputs();
        preview.setCursorPermitted(!show);
        controls.setVisibility(show?View.VISIBLE:View.GONE);
        if(gameOverlay!=null)gameOverlay.setVisibility(show?View.GONE:View.VISIBLE);
        if(!show) immersive(true);
    }

    private void enterDesktopFullscreen() {
        closeGuestKeyboard();
        fullscreenDesktop=true;
        savedOrientation=getRequestedOrientation();
        desktopStage=new FrameLayout(this); desktopStage.setBackgroundColor(Color.BLACK); desktopStage.setMotionEventSplittingEnabled(true);
        homeContent.removeView(guestSurface); homeUi.removeView(controls);
        if(android.os.Build.VERSION.SDK_INT>=28){
            WindowManager.LayoutParams w=getWindow().getAttributes();
            w.layoutInDisplayCutoutMode=android.os.Build.VERSION.SDK_INT>=30 ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(w);
        }
        if(android.os.Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        preview.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));
        desktopStage.addView(guestSurface,new FrameLayout.LayoutParams(-1,-1));
        // Keep the Android navigation gesture area active; Back opens the guest menu.
        preview.setVisibility(View.VISIBLE);
        desktopStage.addView(controls,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        desktopStage.setOnApplyWindowInsetsListener((view,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.navigationBars()|WindowInsets.Type.displayCutout());
                FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)controls.getLayoutParams();
                if(lp.leftMargin!=safe.left||lp.rightMargin!=safe.right||lp.bottomMargin!=safe.bottom){
                    lp.setMargins(safe.left,0,safe.right,safe.bottom);controls.setLayoutParams(lp);
                }
            }
            return insets;
        });
        controls.setVisibility(View.GONE); touchModeButton.setVisibility(View.GONE);
        preview.setCursorPermitted(true);
        updateGameOverlay();
        setContentView(desktopStage);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        immersive(true);
    }

    private void leaveDesktopFullscreen(){leaveDesktopFullscreen(false);}
    private void leaveDesktopFullscreen(boolean keepPreview) {
        if(!fullscreenDesktop) return;
        closeGuestKeyboard(); releaseInputs();
        if(guestKeyboard!=null&&guestKeyboard.getParent()==desktopStage)desktopStage.removeView(guestKeyboard);
        preview.setCursorPermitted(true);
        if(gameOverlay!=null){desktopStage.removeView(gameOverlay);gameOverlay=null;}
        fullscreenDesktop=false;
        desktopStage.removeView(guestSurface); desktopStage.removeView(controls);
        preview.setLayoutParams(new FrameLayout.LayoutParams(-1,-2));
        homeContent.addView(guestSurface,new LinearLayout.LayoutParams(-1,-2));
        homeUi.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        if(!keepPreview){preview.setVisibility(View.GONE); preview.setImageDrawable(null);}
        touchModeButton.setVisibility(View.VISIBLE);
        controls.setVisibility(keepPreview&&running?View.VISIBLE:View.GONE);
        setContentView(homeStage); if(android.os.Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(true); immersive(false);
        if(android.os.Build.VERSION.SDK_INT>=28){
            WindowManager.LayoutParams w=getWindow().getAttributes();
            w.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            getWindow().setAttributes(w);
        }
        setRequestedOrientation(savedOrientation); scroll.post(()->scroll.fullScroll(View.FOCUS_UP));
        desktopStage=null;
    }

    private int[] phoneGuestMode(){
        if(android.os.Build.VERSION.SDK_INT>=30){
            Rect bounds=getWindowManager().getMaximumWindowMetrics().getBounds();
            return GuestDisplay.forScreen(bounds.width(),bounds.height());
        }
        android.util.DisplayMetrics metrics=new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
        return GuestDisplay.forScreen(metrics.widthPixels,metrics.heightPixels);
    }

    private void launchExecutable(String exe, boolean desktop){launchExecutable(exe,desktop,false);}
    private void launchExecutable(String exe, boolean desktop,boolean diagnostic) {launchExecutable(exe,desktop,diagnostic,false);}
    private void launchExecutable(String exe, boolean desktop,boolean diagnostic,boolean safeMode) {
        if (!NativeBridge.available() || exe == null || busy || !executables.contains(exe)) return;

        final boolean wanForThisRun=!safeMode&&GuestNetworkPolicy.wanAllowedForRun(wanPreferred,diagnostic,exe);
        wanSessionAllowed=wanForThisRun;
        activeExe=exe;runProfile=profileFor(exe);overlayMouseButtons=0;gesturePointer.cancel();relativeTouch.cancel();
        guestKeyboard.resetSession();
        busy=true; running=true; NativeBridge.nativeResetFrame(); frameStamp=0; liveFrame=null; livePixels=null; frameWidth=frameHeight=0; scrollMode=false; touchModeButton.setText(getString(R.string.touch_mouse)); stopButton.setEnabled(true); refresh(); preview.setVisibility(View.GONE); preview.setImageDrawable(null);
        preview.setCursorPermitted(true); updateFastCursor();
        final boolean fullscreen=desktop||runProfile.overlay();
        final int[] guestMode=safeMode?new int[]{640,480}:fullscreen?phoneGuestMode():new int[]{800,600};
        if(fullscreen)enterDesktopFullscreen(); startGuestFrames();
        detail.setText(getString(R.string.running_program)+guestPath(exe)+" .");
        worker.execute(() -> {
            String message;
            Bitmap frame=null;
            try {
                File base=sharedExe(exe)?sharedRoot:drive;
                if(sharedExe(exe)&&!sharedAvailable())throw new IOException(getString(R.string.shared_missing));
                File chosen=new File(base,sharedExe(exe)?exe.substring(3):exe);
                if (!chosen.isFile() || !chosen.getCanonicalPath().startsWith(base.getCanonicalPath()+File.separator))
                    throw new IOException(getString(R.string.exe_unavailable));
                if (!output.isDirectory() && !output.mkdirs()) throw new IOException(getString(R.string.output_folder));
                File png = new File(output,"frame.png");
                if (png.exists() && !png.delete()) throw new IOException(getString(R.string.stale_frame));
                final long lanNetworkHandle=safeMode?0:AndroidLanNetwork.selectedHandle(getApplicationContext());
                int code = NativeBridge.nativeRunInteractive(drive.getAbsolutePath(),guestPath(exe),output.getAbsolutePath(),guestMode[0],guestMode[1],sharedAvailable()?sharedRoot.getAbsolutePath():null,wanForThisRun,lanNetworkHandle,safeMode);
                String nativeStatus = localizedStatus(NativeBridge.nativeStatus());
                message=getString(R.string.native_returned)+code+".\n"+nativeStatus;
                if (png.isFile()) {
                    BitmapFactory.Options opt = new BitmapFactory.Options(); opt.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(png.getAbsolutePath(),opt);
                    if (opt.outWidth > 0 && opt.outHeight > 0 && ((long)opt.outWidth*opt.outHeight)<=16777216L)
                        frame=BitmapFactory.decodeFile(png.getAbsolutePath());
                }
                if (frame==null) message+=getString(R.string.no_frame);
            } catch (Throwable e) { message=getString(R.string.native_failed)+e; }
            final String m=message; final Bitmap b=frame;
            runOnUiThread(()->{
                detail.setText(m); if (b!=null) { preview.setImageBitmap(b); preview.setVisibility(View.VISIBLE); }
                abandonControlEditor(); closeGuestKeyboard(); releaseInputs(); disableFastCursor(); running=false; wanSessionAllowed=false; busy=false; resetPerformance(); leaveDesktopFullscreen(); activeExe=null; refresh();
            });
        });
    }
}
