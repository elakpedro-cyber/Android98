package org.neo98.android;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.app.AlertDialog;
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
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends AppCompatActivity {
    private static final int PICK_ZIP = 98;
    private static final int PICK_ISO = 99; private static final int PICK_GAME=100;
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
                    String state=IsoImport.redact(NativeBridge.nativeInstallStatus());
                    if(!state.isEmpty() && !cancelRequested.get()) detail.setText(state);
                } catch(Throwable ignored) {}
            }
            frameHandler.postDelayed(this,500);
        }
    };
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private File drive, output;
    private DriveStore driveStore;
    private String selected;
    private List<String> executables = Collections.emptyList();
    private TextView status, detail, selection;
    private Button importButton, gameImportButton, chooseButton, launchButton, fullscreenLaunchButton, desktopButton, stopButton, mouseButton, smokeButton, gpuSmokeButton, d3dProbeButton, graphicsProbeButton;
    private ImageView preview;
    private boolean busy, running;
    private Button cpuButton, profileButton;
    private boolean fexAvailable,cpuFex;
    private EditText guestText;
    private LinearLayout controls, homeUi, homeContent, setupSection, gameSection, diagnosticsSection;
    private Button setupToggle, diagnosticsToggle, appearanceButton;
    private int appearanceMode=AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    private boolean initialNight, pendingThemeUpdate;
    private boolean setupExpanded=true, diagnosticsExpanded=false, driveReadyBefore=false;
    private ScrollView scroll;
    private Button touchModeButton, fullscreenMenu;
    private FrameLayout desktopStage;
    private boolean scrollMode, fullscreenDesktop;
    private int savedOrientation;
    private int overlayMouseButtons=0, frameWidth=0, frameHeight=0;
    private InputProfile runProfile=InputProfile.DESKTOP;
    private String activeExe;
    private GameControlOverlay gameOverlay;
    private final TouchMouse touchMouse=new TouchMouse((x,y,buttons)->{
        if(running)try{NativeBridge.nativePointer(x,y,buttons);}catch(Throwable ignored){}
    });
    private final RelativeTouch relativeTouch=new RelativeTouch((dx,dy)->sendRelative(dx,dy,overlayMouseButtons));
    private long frameStamp=0; private Bitmap liveFrame; private int[] livePixels;
    private final android.os.Handler frameHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable pollFrame=new Runnable() {
        @Override public void run() {
            if (!running) return;
            showFrameIfNew();
            try { String state=NativeBridge.nativeStatus(); if (state!=null && !state.isEmpty() && stopButton.isEnabled()) if(!state.contentEquals(detail.getText())) detail.setText(state); } catch(Throwable ignored) {}
            frameHandler.postDelayed(this,33);
        }
    };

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
    private String appearanceLabel(){
        return appearanceMode==AppCompatDelegate.MODE_NIGHT_YES?"Dark":
            appearanceMode==AppCompatDelegate.MODE_NIGHT_NO?"Light":"System";
    }
    private void chooseAppearance(){
        if(busy)return;
        final String[] choices={"System default","Light","Dark"};
        final int[] modes={AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,AppCompatDelegate.MODE_NIGHT_NO,AppCompatDelegate.MODE_NIGHT_YES};
        int checked=appearanceMode==modes[1]?1:appearanceMode==modes[2]?2:0;
        new MaterialAlertDialogBuilder(this).setTitle("Appearance")
            .setSingleChoiceItems(choices,checked,(dialog,i)->{
                dialog.dismiss();
                if(appearanceMode==modes[i])return;
                Runnable change=()->{
                    appearanceMode=modes[i];
                    getPreferences(MODE_PRIVATE).edit().putInt("appearance_mode",appearanceMode).apply();
                    recreate();
                };
                if(productKey!=null && productKey.length()>0){
                    new MaterialAlertDialogBuilder(this).setTitle("Change appearance?")
                        .setMessage("The unsaved product key will be cleared. Your installed Windows drive will not change.")
                        .setPositiveButton("Change theme",(d,w)->change.run()).setNegativeButton("Cancel",null).show();
                } else change.run();
            }).setNegativeButton("Cancel",null).show();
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
        setupToggle.setText(!ready?"Windows setup":setupExpanded?"Hide Windows setup":"Windows setup / import");
        setupToggle.setVisibility(ready?View.VISIBLE:View.GONE);
        setupToggle.setEnabled(ready&&!busy);
        sectionVisible(gameSection,ready);
        desktopButton.setVisibility(ready?View.VISIBLE:View.GONE);
        sectionVisible(diagnosticsSection,diagnosticsExpanded);
        diagnosticsToggle.setText(diagnosticsExpanded?"Hide diagnostics":"Advanced / diagnostics");
    }
    @Override public void onCreate(Bundle state) {
        appearanceMode=getPreferences(MODE_PRIVATE).getInt("appearance_mode",AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        getDelegate().setLocalNightMode(appearanceMode);
        super.onCreate(state);
        initialNight=isNight();
        if(state!=null){
            selectedIso=state.getParcelable("selectedIso");
            setupExpanded=state.getBoolean("setupExpanded",true);
            diagnosticsExpanded=state.getBoolean("diagnosticsExpanded",false);
        }
        drive = new File(getFilesDir(), "drive_c");
        driveStore=new DriveStore(getFilesDir());
        output = new File(getFilesDir(), "run_output");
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
        homeUi=root; homeContent=ui; scroll.addView(ui); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1)); setContentView(root);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            }
            return insets;
        });
        MaterialToolbar toolbar=new MaterialToolbar(this);
        toolbar.setTitle("Neo98");
        toolbar.setSubtitle("Android ARM64 / 0.3.9 beta");
        toolbar.setTitleTextColor(onSurface()); toolbar.setSubtitleTextColor(muted());
        toolbar.setBackgroundColor(surface());
        root.addView(toolbar,0,new LinearLayout.LayoutParams(-1,dp(64)));
        appearanceButton=button("Appearance: "+appearanceLabel(),v->chooseAppearance());
        ui.addView(appearanceButton);
        ui.setFocusableInTouchMode(true); ui.requestFocus();
        applySystemBarAppearance();
        LinearLayout runtime=section(ui);
        heading(runtime,"Windows 98");
        desktopButton=button("Start Windows 98",v->launchDesktop());
        desktopButton.setTextSize(16); primary(desktopButton);
        runtime.addView(desktopButton,new LinearLayout.LayoutParams(-1,dp(60)));
        cpuButton=button(cpuLabel(),v->chooseCpu());
        cpuButton.setVisibility(fexAvailable?View.VISIBLE:View.GONE);
        runtime.addView(cpuButton);

        TextView intro = label("Run Windows 98 SE apps on ARM64. Install with your own ISO and product key, or import a prepared drive.", 15);
        intro.setPadding(0,dp(12),0,dp(16)); runtime.addView(intro);
        status = label("Checking native runtime…",14); runtime.addView(status);
        detail = label("",13); detail.setTextIsSelectable(true); detail.setPadding(0,dp(8),0,dp(14)); runtime.addView(detail);
        setupToggle=button("Windows setup / import",v->{setupExpanded=!setupExpanded;updateSections();});
        ui.addView(setupToggle);
        setupSection=section(ui);
        TextView installTitle=label("Windows 98 SE setup",19);
        installTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        installTitle.setPadding(0,dp(12),0,dp(6));
        setupSection.addView(installTitle);
        isoButton=button("1   Choose Windows 98 SE ISO",v->pickIso()); setupSection.addView(isoButton);
        isoLabel=label(selectedIso==null?"No ISO selected.":"ISO selected.",13); setupSection.addView(isoLabel);
        productKey=new TextInputEditText(this);
        productKey.setSingleLine(true);
        productKey.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        productKey.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        productKey.setSaveEnabled(false);
        productKey.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        productKey.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        TextInputLayout keyField=field("Windows product key",productKey);
        keyField.setHelperText("25 characters");
        setupSection.addView(keyField);
        installButton=button("2   Install Windows 98",v->startInstall()); primary(installButton); setupSection.addView(installButton);
        cancelInstallButton=button("Cancel installation",v->cancelInstall()); setupSection.addView(cancelInstallButton);
        installProgress=new LinearProgressIndicator(this); installProgress.setIndeterminate(true); setupSection.addView(installProgress);
        setupHelp=label(NativeBridge.installerAvailable() ?
            "Use your own compatible Windows 98 SE ISO and genuine product key. The key is not saved by Neo98's Android UI." :
            "Direct ISO setup is not available in this native build. An existing prepared Neo98 drive ZIP can still be imported below.",13);
        setupHelp.setPadding(0,dp(6),0,dp(12)); setupSection.addView(setupHelp);
        importButton = button("Advanced: import prepared Neo98 ZIP", v -> pickZip()); setupSection.addView(importButton);
        TextView help = label("ZIP contents: a drive C tree prepared by Neo98, including its .neo98-index and WINDOWS directories. The previous drive is kept until import succeeds.",13);
        help.setPadding(0,dp(6),0,dp(14)); setupSection.addView(help);
        gameSection=section(ui);
        heading(gameSection,"Games & applications");
        gameImportButton=button("Import game EXE / ZIP",v->pickGame());
        gameSection.addView(gameImportButton);
        chooseButton = button("Select guest EXE",v -> chooseExecutable()); gameSection.addView(chooseButton);
        selection = label("",14); selection.setPadding(0,dp(6),0,dp(12)); gameSection.addView(selection);
        profileButton=button("Input profile: select an EXE",v->chooseInputProfile(false));
        gameSection.addView(profileButton);
        launchButton = button("Run guest EXE",v -> launch()); primary(launchButton); gameSection.addView(launchButton);
        fullscreenLaunchButton=button("Run guest EXE fullscreen",v->launchExecutable(selected,true));
        gameSection.addView(fullscreenLaunchButton);
        TextView hint = label("Experimental guest runtime. Rendering and input are limited to supported guest programs. Desktop: tap for LMB, touch with a second finger for RMB at the first contact, drag to move windows. Each game can use direct touch or its own overlay controls. Switch Touch: Scroll to scroll the page. No audio or full hardware emulation is promised.",13);
        hint.setPadding(0,dp(6),0,dp(14)); gameSection.addView(hint);
        diagnosticsToggle=button("Advanced / diagnostics",v->{diagnosticsExpanded=!diagnosticsExpanded;updateSections();});
        ui.addView(diagnosticsToggle);
        diagnosticsSection=section(ui);
        smokeButton=button("Test x86 runtime",v->cpuSmoke()); diagnosticsSection.addView(smokeButton);
        gpuSmokeButton=button("Test Vulkan GPU",v->gpuSmoke()); diagnosticsSection.addView(gpuSmokeButton);
        d3dProbeButton=button("Test Direct3D 6 hardware",v->runDirect3DTest()); diagnosticsSection.addView(d3dProbeButton);
        graphicsProbeButton=button("Graphics tests: DirectDraw / D3D / OpenGL",v->chooseGraphicsProbe());
        diagnosticsSection.addView(graphicsProbeButton);
        TextView about=label("Experimental runtime. Original Neo98 project: horvath456/neo98. Windows and games are not included. No root required.",12);
        about.setPadding(0,dp(6),0,dp(8)); diagnosticsSection.addView(about);
        preview = new ImageView(this); preview.setAdjustViewBounds(true); preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setBackgroundColor(0xff141414); preview.setVisibility(View.GONE);
        ui.addView(preview,new LinearLayout.LayoutParams(-1,-2));
        preview.setOnTouchListener((view,event)->onGuestPointer(event));
        preview.setOnGenericMotionListener((view,event)->onPhysicalMouse(event));
        controls=new LinearLayout(this); controls.setOrientation(LinearLayout.VERTICAL); controls.setVisibility(View.GONE);
        root.addView(controls,new LinearLayout.LayoutParams(-1,-2)); controls.setBackgroundColor(role(com.google.android.material.R.attr.colorSurfaceContainer)); controls.setPadding(dp(8),0,dp(8),dp(4));
        LinearLayout row=new LinearLayout(this);
        stopButton=button("Stop guest",v->{
            try { NativeBridge.nativeStop(); detail.setText("Stopping guest…"); }
            catch (Throwable e) { detail.setText("Stop failed: "+e); }
        });
        mouseButton=button("Controls: Desktop gestures",v->chooseInputProfile(true));
        touchModeButton=button("Touch: Mouse",v->{
            scrollMode=!scrollMode;
            releaseInputs();
            preview.getParent().requestDisallowInterceptTouchEvent(false);
            touchModeButton.setText(scrollMode?"Touch: Scroll":"Touch: Mouse");
        });
        row.addView(stopButton,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(mouseButton,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(touchModeButton,new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(row);
        guestText=new TextInputEditText(this);
        guestText.setSingleLine(true); guestText.setHint("Type into guest");
        guestText.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        controls.addView(field("Type into guest",guestText));
        guestText.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable s) {
                if (s.length()==0) return;
                String typed=s.toString();
                s.clear();
                for (int i=0;i<typed.length();i++) {
                    int ch=typed.charAt(i);
                    int vk=GuestInput.printableVk(ch);
                    sendKey(vk,ch);
                }
            }
        });
        guestText.setOnEditorActionListener((v,action,event)->{sendKey(13,13);return true;});
        addVirtualKeys(new String[]{"Esc","Tab","Enter","Backspace"},new int[]{27,9,13,8});
        addVirtualKeys(new String[]{"Left","Up","Down","Right"},new int[]{37,38,40,39});
        status.setText(NativeBridge.available() ? "ARM64 native runtime library loaded." : "Native runtime unavailable.");
        detail.setText(NativeBridge.available() ? "" : NativeBridge.failure());
        restoreAndScan();
    }

    private void updateScreenFlag() {
        if(visible && (installing || preflighting || running)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    @Override protected void onResume() {
        super.onResume(); visible=true; updateScreenFlag(); if(fullscreenDesktop) immersive(true); else applySystemBarAppearance();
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
            if(busy)pendingThemeUpdate=true; else recreate();
        }
    }
    @Override protected void onPause() {
        releaseInputs(); visible=false; updateScreenFlag(); super.onPause();
    }

    @Override public void onBackPressed() {
        if(fullscreenDesktop && running) { toggleDesktopControls(); return; } if (busy) { Toast.makeText(this,"Wait for the current operation to finish.", Toast.LENGTH_SHORT).show(); return; }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        frameHandler.removeCallbacks(pollInstall);
        if (installing) cancelInstall();
        frameHandler.removeCallbacks(pollFrame);
        releaseInputs();
        if (running) { try { NativeBridge.nativeStop(); } catch(Throwable ignored) {} }
        super.onDestroy();
        worker.shutdown();
    }

    private void configureInstallerToolkit() {
        if(!NativeBridge.available()) return;
        // A theme-only Activity recreation shares the already validated native installer.
        if(NativeBridge.installerAvailable()){
            runOnUiThread(()->detail.setText("Installer ready. Toolkit already verified."));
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
                    GuestImport.extractToolkit(in,stage,(count,bytes)->runOnUiThread(()->detail.setText("Preparing installer toolkit: "+bytes/(1024*1024)+" MiB")));
                }
                if(!stage.renameTo(toolkit)) throw new IOException("Cannot prepare installer toolkit");
            }
            runOnUiThread(()->detail.setText("Checking installer dependencies and QEMU boot…"));
            if(!NativeBridge.nativeConfigureInstaller(toolkit.getAbsolutePath(),getApplicationInfo().nativeLibraryDir)) {
                String message=IsoImport.redact(NativeBridge.nativeInstallStatus());
                if(!message.isEmpty()) runOnUiThread(()->detail.setText(message));
            } else {
                runOnUiThread(()->detail.setText(IsoImport.redact(NativeBridge.nativeInstallStatus())));
                File[] old=getFilesDir().listFiles((d,n)->n.startsWith("installer-toolkit-") && !n.equals(toolkit.getName()));
                if(old!=null) for(File prior:old) try { GuestImport.deleteTree(prior); } catch(IOException ignored) {}
            }
        } catch(Throwable e) {
            runOnUiThread(()->detail.setText("Installer unavailable: "+IsoImport.redact(e.toString())));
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
                executables = GuestImport.isPreparedTree(drive) ? GuestImport.listExecutables(drive) : Collections.emptyList();
                File[] orphanStages = getFilesDir().listFiles((d,n)->n.matches("((import|setup|toolkit)-[0-9a-fA-F-]{36}|setup-[0-9a-fA-F]{8})(\\.registry)?"));
                if (orphanStages != null) for (File orphan : orphanStages) GuestImport.deleteTree(orphan);
                configureInstallerToolkit();
            } catch (Exception e) { error = e.toString(); }
            final String finalError=error;
            runOnUiThread(() -> {
                if (finalError != null) detail.setText(finalError);
                setupHelp.setText(NativeBridge.installerAvailable() ?
                    "Use your own compatible Windows 98 SE ISO and genuine product key. The key is not saved by Neo98's Android UI." :
                    "Direct ISO setup is not available in this native build. A prepared Neo98 drive ZIP can still be imported below.");
                busy=false; preflighting=false; refresh();
            });
        });
    }

    private void refresh() {
        updateScreenFlag();
        updateSections();
        appearanceButton.setEnabled(!busy);
        if(pendingThemeUpdate&&!busy){pendingThemeUpdate=false; frameHandler.post(this::recreate);}
        if(cpuButton!=null)cpuButton.setEnabled(!busy && fexAvailable);
        importButton.setEnabled(!busy); gameImportButton.setEnabled(!busy && desktopExecutable()!=null);
        isoButton.setEnabled(!busy);
        productKey.setEnabled(!busy && NativeBridge.installerAvailable());
        installButton.setEnabled(!busy && selectedIso!=null && NativeBridge.installerAvailable());
        cancelInstallButton.setVisibility(installing?View.VISIBLE:View.GONE);
        installProgress.setVisibility(installing?View.VISIBLE:View.GONE);
        smokeButton.setEnabled(!busy && NativeBridge.available());
        gpuSmokeButton.setEnabled(!busy && NativeBridge.available());
        d3dProbeButton.setEnabled(!busy && NativeBridge.available() && desktopExecutable()!=null); graphicsProbeButton.setEnabled(!busy && NativeBridge.available() && desktopExecutable()!=null);
        if(!fullscreenDesktop) controls.setVisibility(running?View.VISIBLE:View.GONE);
        chooseButton.setEnabled(!busy && !executables.isEmpty());
        desktopButton.setEnabled(!busy && NativeBridge.available() && desktopExecutable()!=null);
        boolean valid = selected != null && executables.contains(selected);
        profileButton.setEnabled(!busy && valid);
        profileButton.setText(valid?"Input profile: "+profileFor(selected).label:"Input profile: select an EXE");
        mouseButton.setText("Controls: "+runProfile.label);
        launchButton.setEnabled(!busy && valid && NativeBridge.available()); fullscreenLaunchButton.setEnabled(!busy && valid && NativeBridge.available());
        if (valid) selection.setText("C:\\" + selected.replace('/','\\'));
        else selection.setText(GuestImport.isPreparedTree(drive) ? executables.size()+" EXE files found" : "No prepared Windows drive installed");
    }

    private String cpuLabel(){return cpuFex?"CPU: FEX (experimental)":"CPU: Unicorn (compatibility)";}
    private void chooseCpu(){
        if(busy||!fexAvailable)return;
        final String[] choices={"Unicorn (compatibility)","FEX (experimental acceleration)"};
        new MaterialAlertDialogBuilder(this).setTitle("x86 CPU engine")
            .setSingleChoiceItems(choices,cpuFex?1:0,(dialog,i)->{
                dialog.dismiss(); final boolean requested=i==1;
                if(requested==cpuFex)return;
                if(NativeBridge.nativeSelectCpu(requested)){
                    cpuFex=requested;
                    getPreferences(MODE_PRIVATE).edit().putBoolean("cpu_fex",cpuFex).apply();
                    cpuButton.setText(cpuLabel()); detail.setText("CPU engine selected for the next guest.");
                } else {
                    new MaterialAlertDialogBuilder(this).setTitle("Restart Neo98")
                        .setMessage("The CPU engine cannot be changed after a guest or diagnostic has started. Save the choice and close Neo98, then reopen it. Your Windows drive is kept.")
                        .setPositiveButton("Save and close",(d,w)->{
                            getPreferences(MODE_PRIVATE).edit().putBoolean("cpu_fex",requested).commit();
                            finishAndRemoveTask(); android.os.Process.killProcess(android.os.Process.myPid());
                        }).setNegativeButton("Cancel",null).show();
                }
            }).setNegativeButton("Cancel",null).show();
    }
    private void cpuSmoke() {
        if (busy || !NativeBridge.available()) return;
        busy=true; refresh(); detail.setText("Executing x86 CPU diagnostic…");
        worker.execute(()->{
            String result;
            try {
                int code=NativeBridge.nativeCpuSmoke();
                result="x86 CPU diagnostic returned "+code+".\n"+NativeBridge.nativeStatus();
            } catch(Throwable e) { result="CPU diagnostic failed: "+e; }
            final String message=result;
            runOnUiThread(()->{ detail.setText(message); busy=false; refresh(); });
        });
    }

    private void gpuSmoke() {
        if(busy || !NativeBridge.available()) return;
        busy=true; refresh(); detail.setText("Testing actual Vulkan hardware drawing and pixel readback.");
        worker.execute(()->{
            String result;
            try {
                int code=NativeBridge.nativeGpuSmoke();
                result=(code==0?"Vulkan hardware test passed.":"Vulkan hardware test failed ("+code+").")+"\n"+NativeBridge.nativeStatus();
            } catch(Throwable e) { result="Vulkan GPU diagnostic unavailable: "+e; }
            final String message=result;
            runOnUiThread(()->{detail.setText(message);busy=false;refresh();});
        });
    }

    private void chooseGraphicsProbe() {
        if(busy || desktopExecutable()==null) return;
        final String[] labels={"DirectDraw (video memory)","Direct3D 5 HAL","Direct3D 6 HAL","Direct3D 7 HAL (DX7+)","Direct3D 8 HAL (DX8+)","Direct3D 9 HAL (DX9+)","OpenGL 1.1 ICD","GDI acceleration (pattern ROP3)","Test game controls (WASD)"};
        final String[] probes={"DDRAWVID.EXE","D3D5HAL.EXE","D3D6HAL.EXE","D3D7HAL.EXE","D3D8HAL.EXE","D3D9HAL.EXE","GL11ICD.EXE","GDIHAL.EXE","INPUTPAD.EXE"};
        new MaterialAlertDialogBuilder(this).setTitle("Guest graphics diagnostics").setItems(labels,(dialog,i)->{
            if(i==2)runDirect3DTest();else {if("INPUTPAD.EXE".equals(probes[i]))saveProfile("NEO98GPU/INPUTPAD.EXE",InputProfile.WASD);runGraphicsProbe(probes[i],"probes/"+probes[i]);}
        }).setNegativeButton("Cancel",null).show();
    }
    private void runDirect3DTest() { runGraphicsProbe("D3D6HAL.EXE","D3D6HAL.EXE"); }
    private void runGraphicsProbe(String name,String asset) {
        if(busy || desktopExecutable()==null) return;
        final String path="NEO98GPU/"+name;
        File test=new File(drive,path), dir=test.getParentFile();
        try {
            if(!test.getCanonicalPath().startsWith(drive.getCanonicalPath()+File.separator))
                throw new IOException("Diagnostic path outside guest drive");
            if(!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create diagnostic folder");
            byte[] code;
            try(InputStream in=getAssets().open(asset); ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
                byte[] buf=new byte[8192]; int n;
                while((n=in.read(buf))!=-1) { bytes.write(buf,0,n); if(bytes.size()>1024*1024) throw new IOException("Diagnostic too large"); }
                code=bytes.toByteArray();
            }
            if(test.exists()) {
                if(test.length()!=code.length) throw new IOException("Existing diagnostic has different contents");
                try(InputStream in=new FileInputStream(test)) {
                    for(byte value:code) if(in.read()!=(value&255)) throw new IOException("Existing diagnostic has different contents");
                }
            } else {
                File pending=File.createTempFile("PROBE-",".tmp",dir);
                try {
                    try(OutputStream out=new FileOutputStream(pending)){out.write(code);}
                    if(test.exists() || !pending.renameTo(test)) throw new IOException("Cannot safely install diagnostic");
                } finally { if(pending.exists()) pending.delete(); }
            }
            executables=GuestImport.listExecutables(drive);
            launchExecutable(path,true);
        } catch(IOException e) { detail.setText("Graphics test unavailable: "+e.getMessage()); }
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
        detail.setText("Canceling installation…");
        if(backendInstalling) {
            try { NativeBridge.nativeCancelInstall(); } catch(Throwable ignored) {}
        }
    }

    private void startInstall() {
        if(busy || selectedIso==null || !NativeBridge.installerAvailable()) return;
        final String key=IsoImport.normalizeKey(productKey.getText());
        if(key==null) {
            productKey.setError("Enter a 25-character Windows product key.");
            return;
        }
        productKey.setText("");
        productKey.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        if(keyboard!=null) keyboard.hideSoftInputFromWindow(productKey.getWindowToken(),0);
        final Uri source=selectedIso;
        busy=true; installing=true; backendInstalling=false; cancelRequested.set(false); refresh();
        detail.setText("Copying ISO into private app storage…");
        frameHandler.postDelayed(pollInstall,500);
        worker.execute(()->{
            File stage=new File(getFilesDir(),"setup-"+UUID.randomUUID().toString().substring(0,8));

            File dest=new File(stage,"drive_c");
            File iso=new File(stage,"setup.iso");
            File logDir=new File(stage,"o");
            boolean promoted=false;
            String error=null;
            try {
                if(!stage.mkdirs() || !logDir.mkdirs()) throw new IOException("Cannot create private installer staging");
                InputStream in=getContentResolver().openInputStream(source);
                if(in==null) throw new IOException("Cannot open selected ISO");
                IsoImport.copy(in,iso,cancelRequested,(bytes)->runOnUiThread(()->{
                    if(!cancelRequested.get()) detail.setText("Copying ISO: "+bytes/(1024*1024)+" MiB");
                }));
                if(cancelRequested.get()) throw new InterruptedIOException("Installation canceled");
                backendInstalling=true;
                if(cancelRequested.get()) throw new InterruptedIOException("Installation canceled");
                int result=NativeBridge.nativeInstall(iso.getAbsolutePath(),dest.getAbsolutePath(),key,logDir.getAbsolutePath());
                backendInstalling=false;
                if(cancelRequested.get()) throw new InterruptedIOException("Installation canceled");
                if(result!=0) throw new IOException("Installer returned "+result+". "+IsoImport.redact(NativeBridge.nativeInstallStatus()));
                if(!GuestImport.isPreparedTree(dest)) throw new IOException("Installer finished without a prepared Neo98 drive");
                List<String> installed=GuestImport.listExecutables(dest);
                if(installed.isEmpty()) throw new IOException("Installer produced no guest EXE files");
                File newJournal=new File(stage,"drive_c.registry");
                if(!newJournal.isFile()) throw new IOException("Installer produced no registry journal");
                driveStore.promote(dest,newJournal);
                promoted=true;
                executables=installed;
                selected=null;
                getPreferences(MODE_PRIVATE).edit().remove("exe").apply();
            } catch(Throwable e) { error=IsoImport.redact(e.toString()); }
            finally {
                backendInstalling=false;
                try { if(stage.exists()) GuestImport.deleteTree(stage); } catch(IOException e) { if(error==null) error="Installer cleanup: "+IsoImport.redact(e.toString()); }

            }
            final String message=error;
            final boolean installed=promoted;
            runOnUiThread(()->{
                busy=false; installing=false; backendInstalling=false;
                frameHandler.removeCallbacks(pollInstall); refresh();
                if(installed) detail.setText("Windows setup completed. "+executables.size()+" guest EXE files available."+(message==null?"":"\n"+message));
                else detail.setText((cancelRequested.get()?"Installation canceled.":"Installation failed.")+" Existing drive retained."+(message==null?"":"\n"+message));
            });
        });
    }

    private void pickGame() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        startActivityForResult(i,PICK_GAME);
    }

    private void importGame(Uri uri) {
        busy=true;refresh();detail.setText("Importing game files into C:/GAMES.");
        worker.execute(()->{
            File stage=new File(getFilesDir(),"import-"+UUID.randomUUID());
            String msg;
            try {
                String name=null;
                try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
                    if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);
                }
                try(InputStream in=getContentResolver().openInputStream(uri)) {
                    if(in==null)throw new IOException("Cannot open selected document");
                    File game=GameImport.install(in,name,drive,stage,(count,bytes)->runOnUiThread(()->detail.setText("Importing: "+bytes/(1024*1024)+" MiB")));
                    executables=GuestImport.listExecutables(drive);
                    List<String> programs=GuestImport.listExecutables(game);
                    if(programs.size()==1){
                        selected=game.getAbsolutePath().substring(drive.getAbsolutePath().length()+1).replace((char)92,'/')+"/"+programs.get(0);
                        getPreferences(MODE_PRIVATE).edit().putString("exe",selected).apply();
                    }
                    msg="Imported game into C:/GAMES/"+game.getName()+". "+programs.size()+" EXE files. Select and run its executable.";
                }
            } catch(Exception e){msg="Game import failed: "+e.getMessage();}
            final String result=msg;
            runOnUiThread(()->{busy=false;refresh();detail.setText(result);});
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
        if(request==PICK_ISO) {
            selectedIso=data.getData();
            String name="ISO document selected";
            try(android.database.Cursor cursor=getContentResolver().query(selectedIso,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
                if(cursor!=null && cursor.moveToFirst()) name=cursor.getString(0);
            } catch(Exception ignored) {}
            isoLabel.setText(name);
            refresh();
        } else if(request==PICK_ZIP) importZip(data.getData()); else if(request==PICK_GAME) importGame(data.getData());
    }

    private void importZip(Uri uri) {
        busy=true; refresh(); detail.setText("Importing ZIP…"); preview.setVisibility(View.GONE);
        worker.execute(() -> {
            File stage = new File(getFilesDir(), "import-" + UUID.randomUUID());

            String error=null;
            boolean promoted=false;
            try {
                InputStream in=getContentResolver().openInputStream(uri);
                if (in==null) throw new IOException("Cannot open selected document");
                File imported;
                try (InputStream source = in) {
                    imported = GuestImport.extract(source, stage, (count,bytes) -> runOnUiThread(
                        () -> detail.setText("Importing: " + count + " entries, " + bytes/(1024*1024)+" MiB")));
                }
                if(!GuestImport.isPreparedTree(imported)) throw new IOException("ZIP lacks the prepared Neo98 .neo98-index sidecar");
                List<String> newlyFound = GuestImport.listExecutables(imported);
                if (newlyFound.isEmpty()) throw new IOException("No guest EXE files found");
                File importedJournal=DriveStore.findArchivedJournal(stage,imported);
                driveStore.promote(imported,importedJournal);
                promoted=true;
                executables=newlyFound;
                selected=null;
                getPreferences(MODE_PRIVATE).edit().remove("exe").apply();
            } catch (Exception e) { error=e.toString(); }
            finally {
                try { if (stage.exists()) GuestImport.deleteTree(stage); } catch (Exception e) { if (error==null) error="Cleanup: "+e; }
                try { File orphanJournal=new File(getFilesDir(),stage.getName()+".registry"); if(orphanJournal.exists()) GuestImport.deleteTree(orphanJournal); } catch(IOException ignored) {}
            }
            final String msg=error;
            final boolean ok=promoted;
            runOnUiThread(() -> {
                busy=false; refresh();
                detail.setText((ok ? "Imported "+executables.size()+" EXE files." : "Import failed. Previous drive retained.")+(msg==null?"":"\n"+msg));
            });
        });
    }

    private void chooseExecutable() {
        if (executables.isEmpty()) return;
        final ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>(executables));
        LinearLayout container=new LinearLayout(this); container.setOrientation(LinearLayout.VERTICAL);
        EditText query=new TextInputEditText(this); query.setSingleLine(true); query.setHint("Search filename or path"); container.addView(query);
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
        AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle("Guest executable (drive C:)").setView(container).setNegativeButton("Cancel",null).create();
        list.setOnItemClickListener((p,v,pos,id)->{
            selected=adapter.getItem(pos); getPreferences(MODE_PRIVATE).edit().putString("exe",selected).apply(); refresh(); dialog.dismiss();
        });
        dialog.show();
    }

    private void addVirtualKeys(String[] labels,int[] keys) {
        LinearLayout row=new LinearLayout(this);
        for(int i=0;i<keys.length;i++) {
            final int vk=keys[i];
            Button b=button(labels[i],v->sendKey(vk, vk==13||vk==9||vk==8||vk==27?vk:0));
            row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        }
        controls.addView(row);
    }

    private void sendKey(int vk, int character) {
        if(!running) return;
        try { NativeBridge.nativeKey(vk,character,true); NativeBridge.nativeKey(vk,character,false); }
        catch(Throwable e) { detail.setText("Guest keyboard unavailable: "+e); }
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
            if(newBitmap) { liveFrame=frame; preview.setImageBitmap(frame); }
            preview.invalidate(); preview.setVisibility(View.VISIBLE);
            if(firstFrame && !fullscreenDesktop) scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        } catch(RuntimeException | LinkageError ignored) {}
    }

    private static boolean isExplorer(String exe){
        return exe!=null && "WINDOWS/EXPLORER.EXE".equalsIgnoreCase(exe);
    }
    private InputProfile profileFor(String exe){
        if(exe==null||isExplorer(exe))return InputProfile.DESKTOP;
        return InputProfile.parse(getPreferences(MODE_PRIVATE).getString("input_profile:"+exe.toLowerCase(Locale.ROOT),null),InputProfile.DIRECT);
    }
    private void saveProfile(String exe,InputProfile p){
        if(exe!=null&&!isExplorer(exe))
            getPreferences(MODE_PRIVATE).edit().putString("input_profile:"+exe.toLowerCase(Locale.ROOT),p.name()).apply();
    }
    private void chooseInputProfile(boolean active){
        if(active&&!running || !active&&(busy||selected==null))return;
        String exe=active?activeExe:selected;
        final InputProfile[] profiles=InputProfile.values();
        final String[] labels=new String[profiles.length];
        for(int i=0;i<profiles.length;i++)labels[i]=profiles[i].label;
        InputProfile current=active?runProfile:profileFor(exe);
        new MaterialAlertDialogBuilder(this).setTitle("Input profile")
            .setSingleChoiceItems(labels,current.ordinal(),(dialog,index)->{
                dialog.dismiss();InputProfile next=profiles[index];saveProfile(exe,next);
                if(active){
                    releaseInputs();runProfile=next;mouseButton.setText("Controls: "+next.label);
                    if(next.overlay()&&!fullscreenDesktop)enterDesktopFullscreen();
                    else updateGameOverlay();
                } else refresh();
            }).setNegativeButton("Cancel",null).show();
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
        touchMouse.cancel();relativeTouch.cancel();
        if(gameOverlay!=null)gameOverlay.releaseAll();
        if(overlayMouseButtons!=0){overlayMouseButtons=0;sendRelative(0,0,0);}
    }
    private void updateGameOverlay(){
        if(desktopStage==null)return;
        if(gameOverlay!=null){gameOverlay.releaseAll();desktopStage.removeView(gameOverlay);gameOverlay=null;}
        if(!runProfile.overlay())return;
        gameOverlay=new GameControlOverlay(this,runProfile,new GameControlOverlay.Sink(){
            public void key(int vk,boolean down){sendHeldKey(vk,down);}
            public void mouse(int mask,boolean down){
                if(down)overlayMouseButtons|=mask;else overlayMouseButtons&=~mask;
                sendRelative(0,0,overlayMouseButtons);
            }
        });
        desktopStage.addView(gameOverlay,1,new FrameLayout.LayoutParams(-1,-1));
        gameOverlay.setVisibility(controls.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
    }
    private int[] map(float x,float y){
        return GuestInput.pointer(x,y,preview.getWidth(),preview.getHeight(),frameWidth,frameHeight);
    }
    private boolean onPhysicalMouse(MotionEvent e){
        if(!running||scrollMode||frameWidth<=0||frameHeight<=0||!e.isFromSource(InputDevice.SOURCE_MOUSE))return false;
        int[] point=map(e.getX(),e.getY());if(point==null)return false;
        int b=e.getButtonState(),mask=((b&MotionEvent.BUTTON_PRIMARY)!=0?1:0)|((b&MotionEvent.BUTTON_SECONDARY)!=0?2:0)|((b&MotionEvent.BUTTON_TERTIARY)!=0?4:0);
        try{NativeBridge.nativePointer(point[0],point[1],mask);}catch(Throwable ignored){}
        return true;
    }
    private boolean onGuestPointer(MotionEvent e) {
        if(!running || scrollMode || frameWidth<=0 || frameHeight<=0) return false;
        if(e.isFromSource(InputDevice.SOURCE_MOUSE))return onPhysicalMouse(e);
        int action=e.getActionMasked(),index=e.getActionIndex();
        if(action==MotionEvent.ACTION_DOWN){
            preview.getParent().requestDisallowInterceptTouchEvent(true);
            if(runProfile.overlay())relativeTouch.down(e.getPointerId(index),e.getX(index),e.getY(index));
            else{
                int[] point=map(e.getX(index),e.getY(index));
                if(point!=null)touchMouse.down(e.getPointerId(index),point[0],point[1],e.getX(index),e.getY(index),
                    ViewConfiguration.get(this).getScaledTouchSlop(),runProfile==InputProfile.DESKTOP);
            }
            return true;
        }
        if(action==MotionEvent.ACTION_POINTER_DOWN){
            if(!runProfile.overlay())touchMouse.secondDown();
            return true;
        }
        if(action==MotionEvent.ACTION_MOVE){
            int id=runProfile.overlay()?relativeTouch.primary():touchMouse.primary();
            int i=id<0?-1:e.findPointerIndex(id);
            if(i>=0){
                if(runProfile.overlay()){
                    float scale=Math.min((float)preview.getWidth()/frameWidth,(float)preview.getHeight()/frameHeight);
                    relativeTouch.move(id,e.getX(i),e.getY(i),scale);
                } else {
                    int[] point=map(e.getX(i),e.getY(i));
                    if(point!=null)touchMouse.move(id,point[0],point[1],e.getX(i),e.getY(i));
                }
            }
            return true;
        }
        if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_POINTER_UP){
            int id=e.getPointerId(index);
            if(runProfile.overlay())relativeTouch.up(id);
            else {int[] point=map(e.getX(index),e.getY(index));if(point!=null)touchMouse.up(id,point[0],point[1],action==MotionEvent.ACTION_UP);else touchMouse.cancel();}
            if(action==MotionEvent.ACTION_UP){preview.getParent().requestDisallowInterceptTouchEvent(false);preview.performClick();}
            return true;
        }
        if(action==MotionEvent.ACTION_CANCEL){
            touchMouse.cancel();relativeTouch.cancel();preview.getParent().requestDisallowInterceptTouchEvent(false);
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

    private void launchDesktop() {
        String exe=desktopExecutable();
        if(!busy && exe!=null) launchExecutable(exe,true);
    }

    private void launch() { launchExecutable(selected,false); }

    private void immersive(boolean enabled) {
        if(android.os.Build.VERSION.SDK_INT>=30) {
            android.view.WindowInsetsController controller=getWindow().getInsetsController();
            if(controller!=null) {
                controller.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if(enabled) controller.hide(android.view.WindowInsets.Type.systemBars());
                else { controller.show(android.view.WindowInsets.Type.systemBars()); applySystemBarAppearance(); }
            }
        } else getWindow().getDecorView().setSystemUiVisibility(enabled ?
            View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0);
        if(!enabled)applySystemBarAppearance();
    }

    private void toggleDesktopControls() {
        if(!fullscreenDesktop) return;
        boolean show=controls.getVisibility()!=View.VISIBLE;
        if(show)releaseInputs();
        controls.setVisibility(show?View.VISIBLE:View.GONE);
        if(gameOverlay!=null)gameOverlay.setVisibility(show?View.GONE:View.VISIBLE);
        fullscreenMenu.setText(show?"Hide":"Menu");
        if(!show) {
            android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
            if(keyboard!=null) keyboard.hideSoftInputFromWindow(guestText.getWindowToken(),0);
            guestText.clearFocus(); immersive(true);
        }
    }

    private void enterDesktopFullscreen() {
        fullscreenDesktop=true;
        savedOrientation=getRequestedOrientation();
        desktopStage=new FrameLayout(this); desktopStage.setBackgroundColor(Color.BLACK); desktopStage.setMotionEventSplittingEnabled(true);
        homeContent.removeView(preview); homeUi.removeView(controls);
        desktopStage.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        preview.setVisibility(View.VISIBLE);
        desktopStage.addView(controls,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        controls.setVisibility(View.GONE); touchModeButton.setVisibility(View.GONE);
        fullscreenMenu=button("Menu",v->toggleDesktopControls());
        fullscreenMenu.setTextSize(11); fullscreenMenu.setMinHeight(0); ((MaterialButton)fullscreenMenu).setInsetTop(0); ((MaterialButton)fullscreenMenu).setInsetBottom(0); fullscreenMenu.setPadding(0,0,0,0);
        FrameLayout.LayoutParams menuParams=new FrameLayout.LayoutParams(dp(64),dp(42),Gravity.TOP|Gravity.RIGHT);
        menuParams.setMargins(dp(8),dp(8),dp(8),dp(8));
        desktopStage.addView(fullscreenMenu,menuParams);
        updateGameOverlay();
        setContentView(desktopStage);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        immersive(true);
    }

    private void leaveDesktopFullscreen() {
        if(!fullscreenDesktop) return;
        releaseInputs();
        if(gameOverlay!=null){desktopStage.removeView(gameOverlay);gameOverlay=null;}
        fullscreenDesktop=false;
        desktopStage.removeView(preview); desktopStage.removeView(controls);
        homeContent.addView(preview,new LinearLayout.LayoutParams(-1,-2));
        homeUi.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        preview.setVisibility(View.GONE); preview.setImageDrawable(null);
        touchModeButton.setVisibility(View.VISIBLE);
        controls.setVisibility(View.GONE);
        setContentView(homeUi); immersive(false);
        setRequestedOrientation(savedOrientation); scroll.post(()->scroll.fullScroll(View.FOCUS_UP));
        desktopStage=null; fullscreenMenu=null;
    }

    private void launchExecutable(String exe, boolean desktop) {
        if (!NativeBridge.available() || exe == null || busy || !executables.contains(exe)) return;

        activeExe=exe;runProfile=profileFor(exe);overlayMouseButtons=0;touchMouse.cancel();relativeTouch.cancel();
        busy=true; running=true; NativeBridge.nativeResetFrame(); frameStamp=0; liveFrame=null; livePixels=null; frameWidth=frameHeight=0; scrollMode=false; touchModeButton.setText("Touch: Mouse"); stopButton.setEnabled(true); refresh(); preview.setVisibility(View.GONE); preview.setImageDrawable(null);
        if(desktop||runProfile.overlay()) enterDesktopFullscreen(); frameHandler.postDelayed(pollFrame,300);
        detail.setText("Running C:\\"+exe.replace('/','\\')+" …");
        worker.execute(() -> {
            String message;
            Bitmap frame=null;
            try {
                File chosen=new File(drive,exe);
                if (!chosen.isFile() || !chosen.getCanonicalPath().startsWith(drive.getCanonicalPath()+File.separator))
                    throw new IOException("Selected EXE is unavailable");
                if (!output.isDirectory() && !output.mkdirs()) throw new IOException("Cannot create output folder");
                File png = new File(output,"frame.png");
                if (png.exists() && !png.delete()) throw new IOException("Cannot remove stale frame");
                int code = NativeBridge.nativeRunInteractive(drive.getAbsolutePath(),"C:\\"+exe.replace('/','\\'), output.getAbsolutePath());
                String nativeStatus = NativeBridge.nativeStatus();
                message="Native run returned "+code+".\n"+nativeStatus;
                if (png.isFile()) {
                    BitmapFactory.Options opt = new BitmapFactory.Options(); opt.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(png.getAbsolutePath(),opt);
                    if (opt.outWidth > 0 && opt.outHeight > 0 && ((long)opt.outWidth*opt.outHeight)<=16777216L)
                        frame=BitmapFactory.decodeFile(png.getAbsolutePath());
                }
                if (frame==null) message+="\nNo guest framebuffer was produced.";
            } catch (Throwable e) { message="Native run failed: "+e; }
            final String m=message; final Bitmap b=frame;
            runOnUiThread(()->{
                detail.setText(m); if (b!=null) { preview.setImageBitmap(b); preview.setVisibility(View.VISIBLE); }
                releaseInputs(); running=false; frameHandler.removeCallbacks(pollFrame); busy=false; leaveDesktopFullscreen(); activeExe=null; refresh();
            });
        });
    }
}















