// SPDX-License-Identifier: GPL-2.0-or-later
#include <jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <unistd.h>
#include <spawn.h>
#include <fcntl.h>
#include <poll.h>
#include <signal.h>
#include <sys/socket.h>
#include <sys/wait.h>
#include <sys/stat.h>
#include <atomic>
#include <chrono>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <mutex>
#include <string>
#include <vector>
#include <map>
extern char **environ;

namespace {
namespace fs = std::filesystem;
std::mutex installer_lock, status_lock, child_lock;
std::atomic<bool> available{false}, cancelled{false};
std::string installer_status = "Installer toolkit not configured";
std::string kit, native_dir;
pid_t child_pid = 0;
void Status(std::string text)
{
    if (text.size() > 1500) text.resize(1500);
    std::lock_guard<std::mutex> lock(status_lock);
    installer_status = std::move(text);
    __android_log_write(ANDROID_LOG_INFO, "Neo98Setup", installer_status.c_str());
}
struct JavaText {
    JNIEnv *env; jstring src; const char *str;
    JavaText(JNIEnv *e, jstring s):env(e),src(s),str(s?e->GetStringUTFChars(s,nullptr):nullptr){}
    ~JavaText(){if(str)env->ReleaseStringUTFChars(src,str);}
};
bool SafeRelative(const fs::path &p)
{
    if (p.empty() || p.is_absolute()) return false;
    for(const auto &part:p) if(part==".." || part==".") return false;
    const auto name=p.generic_string();
    return name.rfind("bin/",0)==0 || name.rfind("lib/python3.14/lib-dynload/",0)==0;
}
bool Starts(const std::string &s,const char *prefix){return s.rfind(prefix,0)==0;}
std::vector<std::string> Environment(const std::string &work)
{
    std::map<std::string,std::string> values;
    for(char **e=environ;e&&*e;++e) {
        std::string value(*e); auto pos=value.find('=');
        if(pos!=std::string::npos)values[value.substr(0,pos)]=value.substr(pos+1);
    }
    values["NEO98_TOOLKIT"]=kit;
    values["PATH"]=kit+"/bin:/system/bin";
    values["LD_LIBRARY_PATH"]=native_dir;
    values["PYTHONHOME"]=kit;
    values["PYTHONNOUSERSITE"]="1";
    values["PYTHONDONTWRITEBYTECODE"]="1";
    values["TESSDATA_PREFIX"]=kit+"/share/tessdata";
    values["HOME"]=work;
    values["TMPDIR"]=work;
    values["XDG_STATE_HOME"]=work;
    values["LC_ALL"]="C.UTF-8";
    values.erase("PYTHONPATH");
    values.erase("LD_PRELOAD");
    std::vector<std::string> env;
    for(const auto &kv:values)env.push_back(kv.first+"="+kv.second);
    return env;
}
int RunChild(std::vector<std::string> arguments,const std::string &work,
             const std::string &secret,int timeout_seconds)
{
    if(cancelled)return 130;
    auto env=Environment(work);
    std::vector<char *> argv,environp;
    for(auto &a:arguments)argv.push_back(a.data());argv.push_back(nullptr);
    for(auto &e:env)environp.push_back(e.data());environp.push_back(nullptr);
    int input[2], output[2];
    if(socketpair(AF_UNIX,SOCK_STREAM|SOCK_CLOEXEC,0,input)<0){Status("Cannot create setup input pipe");return 1;}
    if(pipe2(output,O_CLOEXEC)<0){close(input[0]);close(input[1]);Status("Cannot create setup output pipe");return 1;}
    posix_spawn_file_actions_t actions;posix_spawn_file_actions_init(&actions);
    posix_spawn_file_actions_adddup2(&actions,input[1],STDIN_FILENO);
    posix_spawn_file_actions_adddup2(&actions,output[1],STDOUT_FILENO);
    posix_spawn_file_actions_adddup2(&actions,output[1],STDERR_FILENO);
    for(int fd: {input[0],input[1],output[0],output[1]})posix_spawn_file_actions_addclose(&actions,fd);
    pid_t pid=0;
    const int launched=posix_spawn(&pid,argv[0],&actions,nullptr,argv.data(),environp.data());
    posix_spawn_file_actions_destroy(&actions);close(input[1]);close(output[1]);
    if(launched){close(input[0]);close(output[0]);Status(std::string("Installer process could not start: ")+strerror(launched));return 1;}
    {
        std::lock_guard<std::mutex> lock(child_lock);
        child_pid=pid;if(cancelled)kill(pid,SIGTERM);
    }
    if(!secret.empty()){
        // The product key never appears in args, environment, status or log.
        send(input[0],secret.data(),secret.size(),MSG_NOSIGNAL);
        send(input[0],"\n",1,MSG_NOSIGNAL);
    }
    shutdown(input[0],SHUT_WR);close(input[0]);
    const auto start=std::chrono::steady_clock::now();
    auto kill_at=start;
    bool stopping=false, timed_out=false, eof=false;
    std::string pending;
    auto line = [&](std::string text) {
        if(!secret.empty()){
            size_t at=0;while((at=text.find(secret,at))!=std::string::npos){text.replace(at,secret.size(),"[redacted]");at+=10;}
        }
        if(!text.empty())Status(text);
    };
    int wait_status=0; bool reaped=false;
    while(!eof||!reaped){
        const auto now=std::chrono::steady_clock::now();
        if(!stopping&&(cancelled||now-start>std::chrono::seconds(timeout_seconds))){
            stopping=true;timed_out=!cancelled;kill_at=now+std::chrono::seconds(10);
            if(!reaped)kill(pid,SIGTERM);
        }else if(stopping&&!reaped&&now>=kill_at)kill(pid,SIGKILL);
        pollfd p{output[0],POLLIN|POLLHUP,0};
        if(!eof&&poll(&p,1,100)>0&&p.revents){
            char buffer[4096];ssize_t n=read(output[0],buffer,sizeof buffer);
            if(n>0){
                pending.append(buffer,size_t(n));size_t nl;
                while((nl=pending.find('\n'))!=std::string::npos){
                    line(pending.substr(0,nl));pending.erase(0,nl+1);
                }
                if(pending.size()>8192){line(pending.substr(0,1500));pending.clear();}
            }else if(n==0)eof=true;
        }
        if(!reaped){
            std::lock_guard<std::mutex> lock(child_lock);
            pid_t done=waitpid(pid,&wait_status,WNOHANG);
            if(done==pid||done<0){reaped=true;child_pid=0;}
        }
        if(eof&&!reaped)usleep(10000);
        // A descendant inheriting stdout must not hang a cancelled worker.
        if(reaped&&stopping&&now>=kill_at)break;
    }
    close(output[0]);if(!pending.empty())line(pending);
    if(timed_out){Status("Installer process timed out");return 124;}
    if(cancelled){Status("Setup cancelled");return 130;}
    if(!WIFEXITED(wait_status))return 1;
    return WEXITSTATUS(wait_status);
}
bool Configure(const std::string &toolkit,const std::string &lib)
{
    available=false;cancelled=false;
    std::error_code error;
    kit=fs::canonical(toolkit,error).string();
    if(error||kit.empty()){Status("Installer data directory unavailable");return false;}
    native_dir=fs::canonical(lib,error).string();
    Dl_info location{};
    if(error||native_dir.empty()||!dladdr(reinterpret_cast<void *>(&Configure),&location)||!location.dli_fname||
       fs::canonical(fs::path(location.dli_fname).parent_path(),error)!=fs::path(native_dir)||error){
        Status("Installer executable directory is not the app's packaged native directory");return false;
    }
    std::ifstream manifest(kit+"/installer-links.tsv");
    std::string line;
    unsigned count=0;
    while(std::getline(manifest,line)){
        const auto tab=line.find('\t');if(tab==std::string::npos){Status("Invalid installer package manifest");return false;}
        fs::path relative(line.substr(0,tab));std::string name=line.substr(tab+1);
        if(!SafeRelative(relative)||name.find('/')!=std::string::npos||name.find('\\')!=std::string::npos||
           !Starts(name,"libneo98")||name.size()<4||name.substr(name.size()-3)!=".so"){
            Status("Invalid installer native link");return false;
        }
        fs::path binary=fs::path(native_dir)/name,target=fs::path(kit)/relative;
        if(!fs::is_regular_file(binary,error)||error||access(binary.c_str(),X_OK)!=0){
            Status("Missing packaged installer executable: "+name);return false;
        }
        fs::create_directories(target.parent_path(),error);
        if(error){Status("Cannot prepare installer link directory");return false;}
        auto mode=fs::symlink_status(target,error);
        if(mode.type()==fs::file_type::symlink)fs::remove(target,error);
        else if(fs::exists(mode)){Status("Installer data contains an unexpected executable");return false;}
        error.clear();fs::create_symlink(binary,target,error);
        if(error){Status("Cannot link packaged installer executable: "+error.message());return false;}
        ++count;
    }
    if(count<10){Status("Incomplete installer toolkit manifest");return false;}
    Status("Verifying standalone Python, FAT, OCR and QEMU BIOS");
    int result=RunChild({kit+"/bin/python3","-u",kit+"/neo98/tools/android_installer_preflight.py"},kit,"",90);
    if(result!=0){Status("Installer preflight failed, code "+std::to_string(result)+": "+[](){std::lock_guard<std::mutex> l(status_lock);return installer_status;}());return false;}
    available=true;
    Status("Installer ready: Python, FAT tools, OCR and real QEMU BIOS boot verified");
    return true;
}
}
extern "C" JNIEXPORT jboolean JNICALL Java_org_neo98_android_NativeBridge_nativeConfigureInstaller(
    JNIEnv *env,jobject,jstring root,jstring library)
{
    std::lock_guard<std::mutex> lock(installer_lock);
    JavaText a(env,root),b(env,library);if(!a.str||!b.str)return false;
    try{return Configure(a.str,b.str);}catch(const std::exception &error){Status(std::string("Installer configuration failed: ")+error.what());return false;}
}
extern "C" JNIEXPORT jboolean JNICALL Java_org_neo98_android_NativeBridge_nativeInstallerAvailable(JNIEnv *,jobject)
{
    return available;
}
extern "C" JNIEXPORT jstring JNICALL Java_org_neo98_android_NativeBridge_nativeInstallStatus(JNIEnv *env,jobject)
{
    std::lock_guard<std::mutex> lock(status_lock);
    return env->NewStringUTF(installer_status.c_str());
}
extern "C" JNIEXPORT void JNICALL Java_org_neo98_android_NativeBridge_nativeCancelInstall(JNIEnv *,jobject)
{
    cancelled=true;
    std::lock_guard<std::mutex> lock(child_lock);
    if(child_pid>0)kill(child_pid,SIGTERM);
}
extern "C" JNIEXPORT jint JNICALL Java_org_neo98_android_NativeBridge_nativeInstall(
    JNIEnv *env,jobject,jstring iso,jstring destination,jstring key,jstring output)
{
    std::unique_lock<std::mutex> lock(installer_lock,std::try_to_lock);
    if(!lock.owns_lock())return 2;
    if(!available){Status("Standalone installer toolkit is unavailable");return 2;}
    JavaText a(env,iso),b(env,destination),c(env,key),d(env,output);
    if(!a.str||!b.str||!c.str||!d.str){Status("ISO, destination, key and working folder required");return 2;}
    const std::string product_key(c.str);
    if(product_key.size()!=29){Status("A valid Windows 98 SE product key is required");return 3;}
    cancelled=false;
    try{
        const std::string work(d.str);
        fs::create_directories(fs::path(work)/"w");
        Status("Starting genuine Windows 98 SE Setup from user ISO");
        int result=RunChild({kit+"/bin/python3","-u",kit+"/neo98/tools/setup_win98.py",
            "--user","--iso",a.str,"--target",b.str,"--work",work+"/w","--preview",work+"/setup.png","--key-stdin"},
            work,product_key,7400);
        if(result==0&&!fs::is_regular_file(fs::path(b.str)/".neo98-setup.json")){
            Status("Setup did not produce a completed Neo98 drive");return 1;
        }
        if(result==0)Status("Windows Setup completed; Drive C validated");
        return result;
    }catch(const std::exception &error){Status(std::string("Installer failure: ")+error.what());return 1;}
}
