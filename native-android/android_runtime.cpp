// SPDX-License-Identifier: GPL-2.0-or-later
#include "host_windows_data.h"
#include "host_windows_state_data.h"
#define private public
#include "x86_app.h"
#undef private
#include "linux_session.h"
#include "host_gpu.h"
#include "gpu_backend.h"
#include "android_frame.h"
#include "android_cursor.h"
#include <android/log.h>
#include <jni.h>
#include <mutex>
#include <string>
#include <thread>
#include <chrono>
#include <atomic>
#include <deque>
#include <condition_variable>
#include <sstream>
#include <iomanip>
#include <fstream>

namespace {
std::mutex run_mutex, status_mutex, input_mutex;
std::condition_variable input_wakeup;
std::mutex lan_info_mutex;
bool lan_session_active=false;
std::string lan_session_info, last_idle_lan_info;
struct LanSessionInfo {
    explicit LanSessionInfo(bool interactive,const HostNet::LanEndpoint &lan):active(interactive){
        if(active){std::lock_guard<std::mutex> lock(lan_info_mutex);lan_session_active=true;lan_session_info=lan.Info();}
    }
    ~LanSessionInfo(){if(active){std::lock_guard<std::mutex> lock(lan_info_mutex);lan_session_active=false;lan_session_info.clear();}}
    bool active;
};
bool IsLanDiagnostic(const std::string &exe) {
    std::string path=exe;
    for(char &c:path){if(c=='/')c='\\';if(c>='a'&&c<='z')c=char(c-'a'+'A');}
    return path=="C:\\NEO98GPU\\LANCHECK.EXE"||path=="C:\\NEO98GPU\\LANCHK15.EXE"||path=="C:\\NEO98GPU\\LANCHK16.EXE";
}
bool IsIsolatedDiagnostic(const std::string &exe) {
    std::string path=exe;
    for(char &c:path){if(c=='/')c='\\';if(c>='a'&&c<='z')c=char(c-'a'+'A');}
    constexpr const char *reserved="C:\\NEO98GPU\\";
    if(path.compare(0,strlen(reserved),reserved)!=0)return false;
    const auto name=path.substr(strlen(reserved));
    return name!="NETCHECK.EXE"&&name!="LANCHECK.EXE"&&name!="LANCHK15.EXE"&&name!="LANCHK16.EXE";
}
std::atomic<bool> interactive_active{false}, stop_requested{false};
std::atomic<float> requested_refresh_hz{AndroidFrame::default_refresh_hz};
std::atomic<bool> fast_cursor_enabled{false};
struct InputEvent { enum Kind {Pointer, Relative, Wheel, Key} kind; int a, b, c; };
std::deque<InputEvent> input_queue;
AndroidCursor::Model fast_cursor;
void ReplayCursorLocked()
{
    fast_cursor.BeginReplay();
    for(const auto &event:input_queue)
        if(event.kind==InputEvent::Pointer||event.kind==InputEvent::Relative)
            fast_cursor.Move(event.kind==InputEvent::Relative,event.a,event.b);
}
AndroidCursor::Bounds CursorBounds(int width,int height)
{
    Gdi::RECT clip{0,0,width,height};
    if(User::PointerClipActive())User::PointerClip(&clip);
    return AndroidCursor::Bounds::Make(width,height,clip.left,clip.top,clip.right,clip.bottom);
}
// Called only on the guest owner thread, never by JNI input or display.
void ReconcileCursor(int width,int height)
{
    Gdi::POINT at{};User::CursorPosition(&at);
    const auto bounds=CursorBounds(width,height);
    std::lock_guard<std::mutex> lock(input_mutex);
    fast_cursor.Actual({int(at.x),int(at.y)},bounds);
    ReplayCursorLocked();
}
struct CursorPicture {
    bool separate=false,visible=false;
    int w=0,h=0,hx=0,hy=0;
    std::array<unsigned,AndroidCursor::Capacity> pixels{};
};
CursorPicture ReadCursor(bool console)
{
    CursorPicture picture;
    if(console||!fast_cursor_enabled.load(std::memory_order_relaxed)||User::PointerTrails()>=2)
        return picture;
    picture.separate=true;
    if(!User::PointerVisible())return picture; // hidden is still separate
    unsigned id=0,handle=0;
    if(!X86::Application::HostPointer(id,handle,picture.w,picture.h,picture.hx,picture.hy,
                                    picture.pixels.data(),AndroidCursor::Capacity) ||
       picture.w<=0||picture.h<=0||picture.w>AndroidCursor::MaxSide||picture.h>AndroidCursor::MaxSide||
       picture.hx<0||picture.hy<0||picture.hx>=picture.w||picture.hy>=picture.h) {
        picture.separate=false;return picture;
    }
    // HostPointer converts XOR/inverting pixels to black. Android alpha
    // overlay cannot reproduce destination-dependent inversion, so keep
    // those genuine cursors in the original guest compositor instead.
    auto *owner=static_cast<X86::Application*>(User::PointerOwner());
    X86::Application::PointerPicture original;
    if(!owner||!owner->ResolvePointer(handle,original)||!original.image||
       !original.image->mask||!original.image->color||
       original.image->width!=unsigned(picture.w)||original.image->height!=unsigned(picture.h)) {
        picture.separate=false;return picture;
    }
    for(int i=0;i<picture.w*picture.h;++i) {
        if((original.image->mask[i]&0xffffffu)&&(original.image->color[i]&0xffffffu)){
            picture.separate=false;return picture;
        }
    }
    picture.visible=true;
    return picture;
}
struct InteractiveGuard {
    explicit InteractiveGuard(bool active) {
        std::lock_guard<std::mutex> lock(input_mutex);
        input_queue.clear(); fast_cursor.Reset(); stop_requested = false; interactive_active = active;
    }
    ~InteractiveGuard() {
        std::lock_guard<std::mutex> lock(input_mutex);
        interactive_active = false; input_queue.clear(); fast_cursor.Reset();
    }
};
void Queue(InputEvent event)
{
    std::lock_guard<std::mutex> lock(input_mutex);
    if (!interactive_active) return;
    // Keep button transitions and key events; coalesce adjacent pointer moves.
    // In particular, a zero-delta relative button-down must precede motion
    // so dragging starts at the old cursor position, not at its destination.
    if (event.kind == InputEvent::Pointer && !input_queue.empty() &&
        input_queue.back().kind == InputEvent::Pointer && input_queue.back().c == event.c)
        input_queue.back() = event;
    else if(event.kind==InputEvent::Relative && !input_queue.empty() &&
            input_queue.back().kind==InputEvent::Relative && input_queue.back().c==event.c &&
            (input_queue.back().a!=0 || input_queue.back().b!=0) && (event.a!=0 || event.b!=0)){
        auto &last=input_queue.back();
        last.a=std::clamp(last.a+event.a,-32768,32767);
        last.b=std::clamp(last.b+event.b,-32768,32767);
    } else if(event.kind==InputEvent::Wheel && !input_queue.empty() && input_queue.back().kind==InputEvent::Wheel && (input_queue.back().a>0)==(event.a>0)){
        input_queue.back().a=std::clamp(input_queue.back().a+event.a,-32760,32760);
    } else if (input_queue.size() < 1024)
        input_queue.push_back(event);
    if(fast_cursor.active && (event.kind==InputEvent::Pointer||event.kind==InputEvent::Relative))
        ReplayCursorLocked();
    input_wakeup.notify_one();
}
void DrainInput(X86::Application &app)
{
    std::deque<InputEvent> pending;
    { std::lock_guard<std::mutex> lock(input_mutex);
      pending.swap(input_queue); fast_cursor.BeginDrain(); }
    for (const auto &event : pending)
    {
        if (event.kind == InputEvent::Pointer) {
            int width, height; User::PixelsSize(width, height);
            if (width > 0 && height > 0)
                app.MouseButtons(std::clamp(event.a, 0, width - 1), std::clamp(event.b, 0, height - 1), event.c & 7);
        } else if(event.kind==InputEvent::Relative){
            int width,height;User::PixelsSize(width,height);
            Gdi::POINT at{};User::CursorPosition(&at);
            Gdi::POINT motion{event.a,event.b};
            if(width>0&&height>0)app.MouseButtons(std::clamp(int(at.x)+event.a,0,width-1),
                std::clamp(int(at.y)+event.b,0,height-1),event.c&7,&motion);
        } else if(event.kind==InputEvent::Wheel){
            app.MouseScroll(event.a,0,0);
        } else {
            const unsigned key=static_cast<unsigned>(event.a);
            const bool extended=(key>=0x21&&key<=0x28)||key==0x2d||key==0x2e||key==0xa3||key==0xa5;
            app.RawKey(key,static_cast<unsigned>(event.b),event.c!=0,0,extended);
        }
    }
    if(!pending.empty() && fast_cursor_enabled.load(std::memory_order_relaxed)) {
        int width=0,height=0;User::PixelsSize(width,height);
        ReconcileCursor(width,height);
    }
}
std::string status = "Neo98 Android ARM64 / Unicorn (ready)";
std::string loaded_root;
bool cpu_locked=false;
void SetStatus(const std::string &text)
{
    std::lock_guard<std::mutex> lock(status_mutex);
    status = text;
    __android_log_print(ANDROID_LOG_INFO, "Neo98", "%s", text.c_str());
}
struct JavaString
{
    JNIEnv *env; jstring str; const char *text;
    JavaString(JNIEnv *e, jstring s) : env(e), str(s), text(s ? e->GetStringUTFChars(s, nullptr) : nullptr) {}
    ~JavaString() { if (text) env->ReleaseStringUTFChars(str, text); }
};
}
static int Run(const char *drive_c, const char *guest_exe, const char *output_dir, bool interactive, int desktop_width=0, int desktop_height=0, const char *shared_dir=nullptr, bool network_enabled=false, std::uint64_t lan_network_handle=0, bool safe_mode=false)
{
    std::unique_lock<std::mutex> lock(run_mutex, std::try_to_lock);
    if (!lock.owns_lock()) return 3;
    if (!drive_c || !*drive_c || !guest_exe || !*guest_exe || !output_dir || !*output_dir)
    { SetStatus("Drive, guest executable, and output directory are required"); return 2; }
    InteractiveGuard guard(interactive); if(interactive) AndroidFrame::Reset();
#ifdef NEO98_ANDROID_FEX
    // CLI tests set this before entering. The Android UI defaults to the
    // proven Unicorn backend unless FEX is explicitly selected.
    if(!getenv("NEO98_CPU"))setenv("NEO98_CPU","unicorn",1);
#else
    setenv("NEO98_CPU", "unicorn", 1);
#endif
    std::string executable(guest_exe), root(drive_c), output(output_dir);
    if (executable.size() < 3 || executable[1] != ':')
    { SetStatus("Use a Windows guest path such as C:\\WINDOWS\\EXPLORER.EXE"); return 2; }
    cpu_locked=true;
    const bool fex = X86::ProcessCpuBackend() == X86::CpuBackend::Fex;
    const std::string cpu_name=fex?"FEX":"Unicorn";
    const auto guest_start=std::chrono::steady_clock::now();
    // Upstream registry state is process-wide. Never reuse it for a different drive.
    root = HostSingle::Base(root);
    if (!loaded_root.empty() && loaded_root != root) {
        SetStatus("Switching Drive C requires restarting the Neo98 app process"); return 2;
    }
    LinuxHost::Options options;
    if(interactive && desktop_width>=640 && desktop_width<=1280 && desktop_height>=480 && desktop_height<=600){
        options.desktop_width=static_cast<unsigned>(desktop_width);
        options.desktop_height=static_cast<unsigned>(desktop_height);
        __android_log_print(ANDROID_LOG_INFO,"Neo98Display","Requested guest desktop %dx%d",desktop_width,desktop_height);
    }
    options.safe_mode = safe_mode;
    if (safe_mode) { options.desktop_width=640; options.desktop_height=480; }
    options.exe = executable;
    if (strcasecmp(executable.c_str(), "C:\\WINDOWS\\EXPLORER.EXE")) {
        const auto slash = executable.find_last_of((char)92);
        if (slash != std::string::npos) options.directory = executable.substr(0, slash == 2 ? 3 : slash);
    }
    // Explicit per-run opt-in only. Headless/nativeRun and all callers that
    // do not pass the interactive setting retain the disconnected cable.
    const bool isolated=safe_mode||!interactive||IsIsolatedDiagnostic(executable);
    options.offline = isolated||IsLanDiagnostic(executable)||!network_enabled;
    options.net_listen = "127.0.0.1";
    options.microphone = false;
    options.quiet = true;
    options.printer = output + "/print";
    options.reports = output + "/crash-reports";
    std::string registry = root + ".registry", screenshot = output + "/frame.png";
    std::vector<std::string> args = {"neo98-android", "--drive-c", root, "--registry", registry};
    if(shared_dir && *shared_dir){
        const auto sep=root.find_last_of('/');
        const std::string expected=root.substr(0,sep)+"/Downloads";
        const std::string shared=HostSingle::Base(shared_dir);
        if(sep==std::string::npos||shared!=expected){
            SetStatus("Invalid shared folder path");return 2;
        }
        args.emplace_back("--drive-readonly");
        args.emplace_back("D="+shared);
        __android_log_print(ANDROID_LOG_INFO,"Neo98Storage","Mounted read-only shared drive D:");
    }
    std::vector<char *> argv;
    for (auto &arg : args) argv.push_back(arg.data());
    auto *gpu = HostGpu::Install();
    X86::Application::SetGpuBackend(gpu);
    if (gpu)
        __android_log_print(ANDROID_LOG_INFO, "Neo98Gpu", "Guest renderer %s; D3D shaders pixel=%d vertex=%d; Glide=%d",
            gpu->Name(), int(gpu->PixelShaders()), int(gpu->VertexShaders()), int(gpu->Glide()));
    else __android_log_write(ANDROID_LOG_WARN, "Neo98Gpu", "No GPU backend; guest uses existing 2D software rendering");
    SetStatus(std::string("Loading Windows runtime data; CPU: ")+cpu_name+"; renderer: " + (gpu ? gpu->Name() : "software 2D"));
    struct FlushRegistry { ~FlushRegistry() { Registry::Flush(); } } flush_registry;
    LinuxHost::Session session(static_cast<int>(argv.size()), argv.data(), options);
    HostNet::LanEndpoint lan=isolated?HostNet::LanEndpoint{}:session.network.DiscoverLan();
    if(isolated)lan_network_handle=0;
    if(lan_network_handle){
        std::lock_guard<std::mutex> lock(lan_info_mutex);
        // Java obtained its handle from a fresh idle nativeLanInfo sample.
        // A Wi-Fi/hotspot change between that query and startup must not
        // attach a socket to a different network. Fail LAN closed.
        if(!lan||lan.Info()!=last_idle_lan_info){
            __android_log_write(ANDROID_LOG_WARN,"Neo98Network","LAN changed before launch; network handle rejected; LAN disabled for this session");
            lan={};lan_network_handle=0;
        }
    }
    session.network.RestrictAndroidLan(lan,lan_network_handle);
    LanSessionInfo lan_info(interactive,lan);
    __android_log_print(ANDROID_LOG_INFO,"Neo98Network",
        "Guest IPv4 Internet %s; LAN %s; socket routing %s; TCP listeners confined to selected interface / loopback",
        options.offline?"off":"on",lan?lan.Info().c_str():"unavailable",
        lan_network_handle?"matched Android network":"normal route");
    if (!session.Start())
    {
        if (session.app) loaded_root = root;
        const std::string error = session.startup_error.empty() ?
            session.app ? session.app->Error() : "Could not open drive or load Windows 98 SE runtime data" :
            session.startup_error;
        SetStatus("Guest startup failed: " + error);
        return 1;
    }
    loaded_root = root;
    // Start with the original cursor path until a cursor-free frame and a
    // valid separate snapshot have actually been published.
    User::ShowPointer(interactive);
    const char *observe=getenv("NEO98_ANDROID_OBSERVE_MS");
    const int observation=observe?std::clamp(atoi(observe),100,30000):30000;
    const auto deadline=std::chrono::steady_clock::now()+std::chrono::milliseconds(observation);
    bool shell_ready=false;
    using AndroidFrame::Clock;
    const auto frames_start=Clock::now();
    AndroidFrame::Pacer pacer(frames_start,requested_refresh_hz.load(std::memory_order_relaxed));
    AndroidFrame::FrameReuse reuse;
    const auto initial_skipped_logs=LinuxHost::routine_log_skipped.load(std::memory_order_relaxed);
    AndroidFrame::Timing pump_time, sync_time, render_time, publish_time, frame_time, late_time;
    std::uint64_t missed_slots=0, rate_changes=0;
    auto report_at=frames_start+std::chrono::seconds(5), last_report=frames_start;
    std::uint64_t prev_frames=0, prev_changed=0, prev_copies=0;
    auto metrics = [&](bool final) {
        const auto now=Clock::now();
        const auto c=AndroidFrame::Snapshot();
        const double seconds=std::chrono::duration<double>(now-frames_start).count();
        const double dt=std::chrono::duration<double>(now-last_report).count();
        const auto hz=[](std::uint64_t n,double elapsed) {return elapsed>0?double(n)/elapsed:0.;};
        // A copy is a successful native-to-Java transfer, not proof of a
        // physical display/vsync presentation. A static desktop can produce
        // 60 compositions/sec but zero changed pictures/sec.
        std::ostringstream out;
        out<<std::fixed<<std::setprecision(3)
           <<"{\"target_hz\":"<<pacer.Rate()<<",\"rate_changes\":"<<rate_changes<<",\"elapsed_s\":"<<seconds
           <<",\"compositions\":"<<frame_time.count
           <<",\"valid_frames\":"<<c.valid<<",\"changed_frames\":"<<c.changed
           <<",\"reused_frames\":"<<c.reused
           <<",\"quiet_log_skipped\":"<<(LinuxHost::routine_log_skipped.load(std::memory_order_relaxed)-initial_skipped_logs)
           <<",\"jni_copies\":"<<c.copies<<",\"jni_bytes\":"<<c.copied_bytes
           <<",\"missed_slots\":"<<missed_slots
           <<",\"compose_hz\":"<<hz(frame_time.count,seconds)
           <<",\"changed_hz\":"<<hz(c.changed,seconds)
           <<",\"copy_hz\":"<<hz(c.copies,seconds)
           <<",\"recent_compose_hz\":"<<hz(frame_time.count-prev_frames,dt)
           <<",\"recent_changed_hz\":"<<hz(c.changed-prev_changed,dt)
           <<",\"recent_copy_hz\":"<<hz(c.copies-prev_copies,dt);
        auto timing=[&](const char *name,const AndroidFrame::Timing &t) {
            out<<",\""<<name<<"_mean_ms\":"<<t.MeanMs()
               <<",\""<<name<<"_max_ms\":"<<t.MaxMs();
        };
        timing("guest_pump",pump_time); timing("sync_surfaces",sync_time);
        timing("cpu_render",render_time); timing("publish",publish_time);
        timing("compose",frame_time); timing("deadline_late",late_time);
        timing("jni_copy",c.copy_time);
        out<<"}";
        const std::string json=out.str();
        __android_log_print(ANDROID_LOG_INFO,"Neo98Frame","%s %s",final?"final":"sample",json.c_str());
        prev_frames=frame_time.count;prev_changed=c.changed;prev_copies=c.copies;last_report=now;
        if(final) {
            std::ofstream file(output+"/.frame-metrics.tmp.json");
            file<<json<<"\n";file.close();
            if(file) rename((output+"/.frame-metrics.tmp.json").c_str(),(output+"/frame-metrics.json").c_str());
        }
    };
    auto capture = [&]() {
        const std::string temporary = output + "/.frame.tmp.png";
        if (!session.Screenshot(temporary)) return false;
        if (rename(temporary.c_str(), screenshot.c_str()) != 0) { remove(temporary.c_str()); return false; }
        return true;
    };
    if (interactive) SetStatus(std::string("Guest started; CPU: ")+cpu_name+"; renderer: " + (gpu ? gpu->Name() : "software 2D") + " (composed frame readback)");
    while (!session.Finished() && !stop_requested && (interactive || std::chrono::steady_clock::now() < deadline))
    {
        if (interactive) DrainInput(*session.app);
        const auto pump_start=Clock::now();
        const auto pump_state=session.app->Pump(8);
        if(interactive) pump_time.Add(Clock::now()-pump_start);
        if(!shell_ready && User::FindWindow("Shell_TrayWnd",nullptr) && User::FindWindow("Progman",nullptr)){
            shell_ready=true;
            const auto ms=std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now()-guest_start).count();
            __android_log_print(ANDROID_LOG_INFO,"Neo98CPU","%s shell tray and Progman created in %lld ms",cpu_name.c_str(),(long long)ms);
            fprintf(stderr,"NEO98 CPU %s shell tray and Progman created in %lld ms\n",cpu_name.c_str(),(long long)ms);
        }
        const auto frame_start=Clock::now();
        if(interactive && pacer.SetRate(requested_refresh_hz.load(std::memory_order_relaxed),frame_start))
            ++rate_changes;
        if (interactive && pacer.Due(frame_start)) {
            late_time.Add(pacer.Lateness(frame_start));
            session.app->SyncSurfaces();
            const auto sync_end=Clock::now();
            sync_time.Add(sync_end-frame_start);
            const auto *console=session.app->ConsolePixels();
            const auto cursor=ReadCursor(console!=nullptr);
            User::ShowPointer(!cursor.separate);
            User::Render();
            const auto render_end=Clock::now();
            render_time.Add(render_end-sync_end);
            int w=0,h=0;
            const auto *pixels=reinterpret_cast<const unsigned char*>(console);
            if(pixels){w=800;h=600;}else User::PixelsSize(w,h);
            bool published=false;
            if(reuse.CanReuse(User::FrameSerial(),w,h,frame_start,console!=nullptr))
                published=AndroidFrame::Retain(w,h);
            if(!published){
                if(!pixels){pixels=User::Pixels();User::PixelsSize(w,h);}
                // Some guests briefly have no materialized surface on startup.
                // Keep the last good picture; only remember successful samples.
                published=AndroidFrame::Publish(pixels,w,h);
                if(published)reuse.Sampled(User::FrameSerial(),w,h,frame_start,console!=nullptr);
            }
            if(published) {
                Gdi::POINT at{};User::CursorPosition(&at);
                const auto bounds=CursorBounds(w,h);
                std::lock_guard<std::mutex> cursor_lock(input_mutex);
                fast_cursor.Actual({int(at.x),int(at.y)},bounds);
                ReplayCursorLocked();
                fast_cursor.SetFrame(cursor.separate,cursor.visible,cursor.w,cursor.h,
                                     cursor.hx,cursor.hy,cursor.pixels.data());
            }
            const auto frame_end=Clock::now();
            publish_time.Add(frame_end-render_end);
            frame_time.Add(frame_end-frame_start);
            missed_slots+=pacer.Complete(frame_end);
        }
        if(interactive && Clock::now()>=report_at) {
            metrics(false);
            report_at=Clock::now()+std::chrono::seconds(5);
        }
        // A wrapper application (or a game calling Sleep/recv) can be idle
        // while a child is runnable. Merely checking the parent would throttle
        // games; verify the entire guest session has no runnable thread.
        if(interactive && pump_state==X86::Application::Idle && !session.app->SystemRunnable()) {
            const bool input_wait=X86::Application::SessionWaitingForInput();
            // The input-only case has no pending network wait or deadline.
            // Timed waits and network events are polled at most 1ms later.
            // A runnable guest is never artificially slept.
            const auto now=Clock::now();
            const auto wake=std::min(pacer.Next(),now+std::chrono::milliseconds(input_wait?4:1));
            if(wake>now){
                std::unique_lock<std::mutex> lock(input_mutex);
                input_wakeup.wait_until(lock,wake,[&]{
                    return !input_queue.empty()||stop_requested.load(std::memory_order_relaxed)
                        ||requested_refresh_hz.load(std::memory_order_relaxed)!=pacer.Rate();
                });
            }
        } else if(!interactive && X86::Application::SessionWaitingForInput()) {
            if (!observe && User::LiveWindows()) break;
            std::this_thread::sleep_for(std::chrono::milliseconds(1));
        }
    }
    if(interactive) {
        User::ShowPointer(true); // restore the original cursor for diagnostics
        {std::lock_guard<std::mutex> cursor_lock(input_mutex);fast_cursor.Reset();}
        metrics(true);
    }
    session.Describe();
    if (session.app->Status() == X86::Application::Failed || X86::Application::FailedChildren())
    { SetStatus(std::string("Guest failed: ") + session.app->Error()); return 1; }
    if (!capture())
    { SetStatus("Guest ran but frame.png could not be written"); return 1; }
    const std::string details = " (calls=" + std::to_string(session.app->ApiCalls()) +
        ", windows=" + std::to_string(User::LiveWindows()) + ")";
    if (stop_requested) { SetStatus("Guest stopped by host" + details); return 0; }
    if (session.Finished()) {
        int result = session.Result(); SetStatus("Guest exited with code " + std::to_string(result) + details); return result;
    }
    if (X86::Application::SessionWaitingForInput() && User::LiveWindows()) {
        SetStatus("Guest reached input wait; frame.png captured" + details); return 0;
    }
    SetStatus("Guest reached 30-second observation limit; frame.png captured" + details);
    return 124;
}
extern "C" int neo98_android_run(const char *drive_c, const char *guest_exe, const char *output_dir)
{
    return Run(drive_c, guest_exe, output_dir, false, 0, 0, nullptr, false, 0);
}
extern "C" int neo98_android_cpu_smoke()
{
    std::unique_lock<std::mutex> lock(run_mutex, std::try_to_lock);
    if (!lock.owns_lock()) return 3;
    if(!getenv("NEO98_CPU"))setenv("NEO98_CPU","unicorn",1);
    X86::Cpu *raw = nullptr;
    cpu_locked=true;
    const auto backend = X86::ProcessCpuBackend();
    const std::string cpu_name=backend==X86::CpuBackend::Fex?"FEX":"Unicorn";
    unsigned error = X86::CreateCpu(backend, raw, "Android native smoke");
    std::unique_ptr<X86::Cpu> cpu(raw);
    constexpr unsigned address = 0x10000;
    // mov eax, 0x1234; add eax, 0x4321; nop
    const unsigned char code[] = {0xb8, 0x34, 0x12, 0, 0, 0x05, 0x21, 0x43, 0, 0, 0x90};
    unsigned result = 0;
    if (!error && !cpu) error = X86::CpuError::Arch;
    if (!error) error = cpu->Map(address, 0x10000, X86::Prot::All);
    if (!error) error = cpu->Write(address, code, sizeof code);
    if (!error) error = cpu->Run(address, address + sizeof code);
    if (!error) error = cpu->Get(X86::Reg::Eax, result);
    if (error || result != 0x5555) {
        SetStatus(cpu_name+" native x86 smoke failed: error=" + std::to_string(error) +
                  ", EAX=" + std::to_string(result)); return 1;
    }
    SetStatus(cpu_name+" native x86 smoke passed: EAX=0x5555");
    return 0;
}
extern "C" const char *neo98_android_status()
{
    thread_local std::string copy;
    std::lock_guard<std::mutex> lock(status_mutex);
    copy = status;
    return copy.c_str();
}
extern "C" JNIEXPORT jint JNICALL Java_org_neo98_android_NativeBridge_nativeRun(
    JNIEnv *env, jobject, jstring drive, jstring exe, jstring output)
{
    JavaString a(env, drive), b(env, exe), c(env, output);
    return neo98_android_run(a.text, b.text, c.text);
}
extern "C" JNIEXPORT jstring JNICALL Java_org_neo98_android_NativeBridge_nativeStatus(JNIEnv *env, jobject)
{
    return env->NewStringUTF(neo98_android_status());
}

extern "C" JNIEXPORT jint JNICALL Java_org_neo98_android_NativeBridge_nativeRunInteractive(
    JNIEnv *env, jobject, jstring drive, jstring exe, jstring output, jint desktop_width, jint desktop_height, jstring shared, jboolean networkEnabled, jlong lanNetworkHandle, jboolean safeMode)
{
    JavaString a(env, drive), b(env, exe), c(env, output);
    JavaString d(env, shared);
    return Run(a.text, b.text, c.text, true, desktop_width, desktop_height, d.text, networkEnabled==JNI_TRUE, static_cast<std::uint64_t>(lanNetworkHandle), safeMode==JNI_TRUE);
}
extern "C" JNIEXPORT jstring JNICALL Java_org_neo98_android_NativeBridge_nativeLanInfo(
    JNIEnv *env, jclass)
{
    {
        std::lock_guard<std::mutex> lock(lan_info_mutex);
        if(lan_session_active)return env->NewStringUTF(lan_session_info.c_str());
    }
    HostNet::PosixSockets probe;
    const auto info=probe.DiscoverLan().Info();
    std::lock_guard<std::mutex> lock(lan_info_mutex);
    if(lan_session_active)return env->NewStringUTF(lan_session_info.c_str());
    last_idle_lan_info=info;
    return env->NewStringUTF(info.c_str());
}
extern "C" JNIEXPORT void JNICALL Java_org_neo98_android_NativeBridge_nativeSetRefreshRate(
    JNIEnv *, jclass, jfloat hz)
{
    if(AndroidFrame::ValidRefreshRate(hz)){
        const auto old=requested_refresh_hz.exchange(hz,std::memory_order_relaxed);
        if(old!=hz) input_wakeup.notify_one();
    }
}
extern "C" JNIEXPORT void JNICALL Java_org_neo98_android_NativeBridge_nativeSetFastCursorEnabled(
    JNIEnv *, jclass, jboolean enabled)
{
    fast_cursor_enabled.store(enabled!=JNI_FALSE,std::memory_order_relaxed);
}
extern "C" JNIEXPORT jlong JNICALL Java_org_neo98_android_NativeBridge_nativeCopyCursor(
    JNIEnv *env, jclass, jintArray argb, jintArray state, jlong last)
{
    if(!argb||!state||env->GetArrayLength(argb)<AndroidCursor::Capacity||env->GetArrayLength(state)<10)return 0;
    std::lock_guard<std::mutex> lock(input_mutex);
    const auto values=fast_cursor.State();
    env->SetIntArrayRegion(state,0,10,values.data());
    if(env->ExceptionCheck()||!fast_cursor.initialized)return 0;
    if(last!=static_cast<jlong>(fast_cursor.serial)&&fast_cursor.width&&fast_cursor.height){
        static_assert(sizeof(jint)==sizeof(std::uint32_t));
        env->SetIntArrayRegion(argb,0,fast_cursor.width*fast_cursor.height,
                               reinterpret_cast<const jint*>(fast_cursor.pixels.data()));
        if(env->ExceptionCheck())return 0;
    }
    return static_cast<jlong>(fast_cursor.serial);
}
extern "C" JNIEXPORT void JNICALL Java_org_neo98_android_NativeBridge_nativeStop(JNIEnv *, jobject)
{
    stop_requested = true;
    input_wakeup.notify_one();
}
extern "C" JNIEXPORT void JNICALL Java_org_neo98_android_NativeBridge_nativePointer(
    JNIEnv *, jobject, jint x, jint y, jint buttons)
{
    Queue({InputEvent::Pointer, x, y, buttons});
}
extern "C" JNIEXPORT void JNICALL Java_org_neo98_android_NativeBridge_nativeRelativePointer(
    JNIEnv *, jobject, jint dx, jint dy, jint buttons)
{
    Queue({InputEvent::Relative,std::clamp(dx,-32768,32767),std::clamp(dy,-32768,32767),buttons&7});
}
extern "C" JNIEXPORT void JNICALL Java_org_neo98_android_NativeBridge_nativeWheel(
    JNIEnv *, jobject, jint units)
{
    if(units)Queue({InputEvent::Wheel,std::clamp(units,-32760,32760),0,0});
}
extern "C" JNIEXPORT void JNICALL Java_org_neo98_android_NativeBridge_nativeKey(
    JNIEnv *, jobject, jint vk, jint character, jboolean down)
{
    Queue({InputEvent::Key, vk, character, down ? 1 : 0});
}
extern "C" JNIEXPORT jint JNICALL Java_org_neo98_android_NativeBridge_nativeCpuSmoke(JNIEnv *, jobject)
{
    return neo98_android_cpu_smoke();
}

extern "C" JNIEXPORT jint JNICALL Java_org_neo98_android_NativeBridge_nativeGpuSmoke(JNIEnv *, jobject)
{
    // This backend's retained GPU state belongs to one guest thread.
    std::unique_lock<std::mutex> lock(run_mutex, std::try_to_lock);
    if (!lock.owns_lock()) return 3;
    auto *gpu = HostGpu::Install();
    if (!gpu) { SetStatus("Vulkan hardware backend unavailable"); return 1; }
    std::vector<unsigned> pixels(64*64, 0);
    Gpu::Surface surface;
    surface.bits = reinterpret_cast<unsigned char *>(pixels.data());
    surface.width = surface.height = 64; surface.pitch = 64*4; surface.bit_count = 32;
    surface.r_mask = 0xff0000; surface.g_mask = 0xff00; surface.b_mask = 0xff;
    surface.owner = 0xffffff00u; surface.handle = 1; surface.generation = 1;
    Gpu::State state; state.viewport_width = state.viewport_height = 64; state.render[22] = 1;
    struct Vertex { float x,y,z,rhw; unsigned color; };
    const Vertex vertices[] = {{4,4,0,1,0xffff0000},{60,4,0,1,0xffff0000},{4,60,0,1,0xffff0000}};
    Gpu::Draw draw; draw.primitive = Gpu::TriangleList; draw.fvf = 0x44;
    draw.stride = sizeof(Vertex); draw.vertices = reinterpret_cast<const unsigned char *>(vertices);
    draw.vertex_count = 3; draw.primitive_count = 1;
    auto render = [&]() {
        if (!gpu->Begin(surface, nullptr)) return false;
        gpu->Clear(1, 0xff0000ff, 1, 0, nullptr, 0, state);
        gpu->Draw(draw, state); gpu->End(); gpu->Sync(surface, false);
        return (pixels[63*64+63] & 0xffffff) == 0xff;
    };
    bool okay = render() && (pixels[16*64+16] & 0xffffff) == 0xff0000;
    bool shader = gpu->PixelShaders();
    if (okay && shader) {
        const unsigned tokens[] = {0xffff0100u, 1, 0x800f0000u, 0xa0e40000u, 0xffff};
        state.pixel_shader = {tokens, 5, 0xffff};
        state.ps_constants[0][1] = state.ps_constants[0][3] = 1;
        okay = render() && (pixels[16*64+16] & 0xffffff) == 0x00ff00;
    }
    gpu->Forget(surface.owner, surface.handle);
    gpu->Release(surface.bits, pixels.size()*4);
    const std::string description = std::string(gpu->Name()) +
        (okay ? " GPU triangle/readback passed" : " GPU triangle/readback FAILED") +
        (shader ? " (including programmable pixel shader)" : " (fixed-function only)");
    SetStatus(description);
    __android_log_write(okay ? ANDROID_LOG_INFO : ANDROID_LOG_ERROR, "Neo98Gpu", description.c_str());
    return okay ? 0 : 1;
}

extern "C" JNIEXPORT jlongArray JNICALL Java_org_neo98_android_NativeBridge_nativePerformanceStats(
    JNIEnv *env,jclass)
{
    // Sample the GPU driver only when the UI requests the OSD. The ordinary
    // frame path incurs no new pixel scan or driver I/O.
    const auto gpu=AndroidPerf::DeviceGpuBusy();
    const auto frames=AndroidFrame::Snapshot();
    const auto cpu=AndroidPerf::ClockNs(CLOCK_PROCESS_CPUTIME_ID);
    const auto now=AndroidPerf::ClockNs(CLOCK_MONOTONIC);
    // [changed sampled guest pictures, valid produced pictures incl. repeats,
    //  rolling producer completion interval us, all-thread CPU ns,
    //  device-wide GPU busy percent x100 or -1, monotonic wall ns]
    const jlong values[]={static_cast<jlong>(frames.changed),static_cast<jlong>(frames.valid),
                          static_cast<jlong>(frames.intervals.MeanUs()),cpu,gpu,now};
    jlongArray result=env->NewLongArray(6);
    if(result)env->SetLongArrayRegion(result,0,6,values);
    return result;
}
extern "C" JNIEXPORT jlong JNICALL Java_org_neo98_android_NativeBridge_nativeFrameInfo(JNIEnv *, jobject)
{
    return AndroidFrame::Info();
}
extern "C" JNIEXPORT jlong JNICALL Java_org_neo98_android_NativeBridge_nativeCopyFrame(JNIEnv *env,jobject,jobject bitmap,jlong last)
{
    return AndroidFrame::Copy(env,bitmap,last);
}
extern "C" JNIEXPORT jlong JNICALL Java_org_neo98_android_NativeBridge_nativeCopyPixels(JNIEnv *env,jobject,jintArray pixels,jint w,jint h,jlong last)
{
    return AndroidFrame::CopyPixels(env,pixels,w,h,last);
}
extern "C" JNIEXPORT void JNICALL Java_org_neo98_android_NativeBridge_nativeResetFrame(JNIEnv *,jobject)
{
    AndroidFrame::Reset();
}
extern "C" JNIEXPORT jboolean JNICALL Java_org_neo98_android_NativeBridge_nativeFexAvailable(JNIEnv *,jobject) {
#ifdef NEO98_ANDROID_FEX
    return true;
#else
    return false;
#endif
}
extern "C" JNIEXPORT jboolean JNICALL Java_org_neo98_android_NativeBridge_nativeSelectCpu(JNIEnv *,jobject,jboolean fex) {
    std::unique_lock<std::mutex> lock(run_mutex,std::try_to_lock);
    if(!lock.owns_lock()) return false;
#ifndef NEO98_ANDROID_FEX
    if(fex)return false;
#endif
    const auto current=X86::ProcessCpuBackend();
    if(cpu_locked && ((current==X86::CpuBackend::Fex)!=bool(fex)))return false;
    setenv("NEO98_CPU",fex?"fex":"unicorn",1);
    SetStatus(std::string("Neo98 Android ARM64 / ")+(fex?"FEX":"Unicorn")+" (ready)");
    return true;
}