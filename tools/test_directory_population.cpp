// SPDX-License-Identifier: GPL-2.0-or-later
// Cold Explorer-like enumeration of the real read-only host volume. This
// creates synthetic files only; no Windows installation or guest is needed.
#include "../src/files.h"
#include "../src/volume.h"
#include "../src/system_tree.h"
#include "host_volume.h"
#include <cassert>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <string>
#include <vector>

using namespace Files;
namespace fs=std::filesystem;
using Clock=std::chrono::steady_clock;

static std::string Name(unsigned i)
{
    char name[32];snprintf(name,sizeof name,"FILE%04u.TXT",i);return name;
}
static void Plant(const fs::path &root,unsigned count)
{
    fs::create_directories(root);
    for(unsigned i=0;i<count;++i){
        FILE *file=fopen((root/Name(i)).string().c_str(),"wb");
        assert(file);fputc(int(i&255),file);fclose(file);
    }
}
static double Once(const fs::path &root,unsigned count)
{
    Volume::Clear();SystemTree::Mount(nullptr);
    HostVolume::Drive disk;
    assert(disk.Open(root.string().c_str(),false,"Shared"));
    Volume::Mount('D',&disk,Volume::Fixed,false);
    Store store;
    U dir,id,cursor=0;assert(!store.Lookup("D:\\",dir));
    auto begin=Clock::now();
    unsigned enumerated=0;U previous=0;
    while(!store.EnumerateNext(dir,cursor,id)){
        const Node *n=store.Get(id);
        assert(n&&id>previous&&n->parent==dir&&n->size==1);
        assert(Name(enumerated)==n->name);
        previous=id;++enumerated;
    }
    auto end=Clock::now();
    assert(enumerated==count);
    assert(!fs::exists(root/".neo98-index")); // readonly D: remains readonly
    return std::chrono::duration<double,std::milli>(end-begin).count();
}
int main(int argc,char **argv)
{
    if(argc!=2)return 2;
    Configure(24576,DataCapacity);
    const fs::path base(argv[1]);
    for(unsigned count:{1000u,2000u}){
        const fs::path root=base/std::to_string(count);
        Plant(root,count);
        std::vector<double> samples;
        for(unsigned r=0;r<3;++r)samples.push_back(Once(root,count));
        std::sort(samples.begin(),samples.end());
        printf("%u entries: median %.3f ms (%.3f, %.3f, %.3f)\n",count,samples[1],samples[0],samples[1],samples[2]);
    }
    Volume::Clear();
}
