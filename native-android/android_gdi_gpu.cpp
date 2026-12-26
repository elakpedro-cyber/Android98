// SPDX-License-Identifier: GPL-2.0-or-later
#include "android_gdi_gpu.h"
#include <vulkan/vulkan.h>
#include <android/log.h>
#include <algorithm>
#include <chrono>
#include <cstring>
#include <vector>
#include <mutex>
#include NEO98_VULKAN_SHADERS_HEADER
namespace AndroidGdi {
namespace {
struct Accelerator {
 VkInstance instance{};
 VkPhysicalDevice physical{};
 VkDevice device{};
 VkQueue queue{};
 VkCommandPool pool{};
 VkCommandBuffer cmd{};
 VkFence fence{};
 VkDescriptorSetLayout set_layout{};
 VkPipelineLayout layout{};
 VkPipeline pipeline{};
 VkDescriptorPool descriptors{};
 VkDescriptorSet set{};
 VkBuffer buffer{};
 VkDeviceMemory memory{};
 void *mapped{};
 VkDeviceSize capacity{};
 VkPhysicalDeviceProperties props{};
 bool ready=false, tried=false;
 unsigned calls=0;
 std::mutex mutex;
 ~Accelerator(){
  if(device) {
   vkDeviceWaitIdle(device); drop();
   if(pipeline)vkDestroyPipeline(device,pipeline,nullptr);
   if(descriptors)vkDestroyDescriptorPool(device,descriptors,nullptr);
   if(layout)vkDestroyPipelineLayout(device,layout,nullptr);
   if(set_layout)vkDestroyDescriptorSetLayout(device,set_layout,nullptr);
   if(fence)vkDestroyFence(device,fence,nullptr);
   if(pool)vkDestroyCommandPool(device,pool,nullptr);
   vkDestroyDevice(device,nullptr);
  }
  if(instance)vkDestroyInstance(instance,nullptr);
 }
 void drop(){
  if(mapped)vkUnmapMemory(device,memory);
  if(buffer)vkDestroyBuffer(device,buffer,nullptr);
  if(memory)vkFreeMemory(device,memory,nullptr);
  mapped=nullptr;buffer={};memory={};capacity=0;
 }
 bool init(){
  if(tried)return ready; tried=true;
  VkInstanceCreateInfo ii{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
  if(vkCreateInstance(&ii,nullptr,&instance)!=VK_SUCCESS)return false;
  uint32_t count=0; vkEnumeratePhysicalDevices(instance,&count,nullptr);
  std::vector<VkPhysicalDevice> devices(count);vkEnumeratePhysicalDevices(instance,&count,devices.data());
  uint32_t family=0;
  for(auto p:devices){
   VkPhysicalDeviceProperties q{};vkGetPhysicalDeviceProperties(p,&q);
   if(q.deviceType==VK_PHYSICAL_DEVICE_TYPE_CPU)continue;
   uint32_t n=0;vkGetPhysicalDeviceQueueFamilyProperties(p,&n,nullptr);
   std::vector<VkQueueFamilyProperties> families(n);vkGetPhysicalDeviceQueueFamilyProperties(p,&n,families.data());
   for(uint32_t i=0;i<n;++i)if(families[i].queueFlags&VK_QUEUE_COMPUTE_BIT){physical=p;props=q;family=i;break;}
   if(physical)break;
  }
  if(!physical)return false;
  float priority=1;
  VkDeviceQueueCreateInfo qi{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};qi.queueFamilyIndex=family;qi.queueCount=1;qi.pQueuePriorities=&priority;
  VkDeviceCreateInfo di{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};di.queueCreateInfoCount=1;di.pQueueCreateInfos=&qi;
  if(vkCreateDevice(physical,&di,nullptr,&device)!=VK_SUCCESS)return false;
  vkGetDeviceQueue(device,family,0,&queue);
  VkCommandPoolCreateInfo pi{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};pi.queueFamilyIndex=family;pi.flags=VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
  if(vkCreateCommandPool(device,&pi,nullptr,&pool)!=VK_SUCCESS)return false;
  VkCommandBufferAllocateInfo ca{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};ca.commandPool=pool;ca.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY;ca.commandBufferCount=1;
  if(vkAllocateCommandBuffers(device,&ca,&cmd)!=VK_SUCCESS)return false;
  VkFenceCreateInfo fi{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};if(vkCreateFence(device,&fi,nullptr,&fence)!=VK_SUCCESS)return false;
  VkDescriptorSetLayoutBinding binding{0,VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,1,VK_SHADER_STAGE_COMPUTE_BIT,nullptr};
  VkDescriptorSetLayoutCreateInfo sl{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};sl.bindingCount=1;sl.pBindings=&binding;
  if(vkCreateDescriptorSetLayout(device,&sl,nullptr,&set_layout)!=VK_SUCCESS)return false;
  VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT,0,32};
  VkPipelineLayoutCreateInfo pl{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};pl.setLayoutCount=1;pl.pSetLayouts=&set_layout;pl.pushConstantRangeCount=1;pl.pPushConstantRanges=&range;
  if(vkCreatePipelineLayout(device,&pl,nullptr,&layout)!=VK_SUCCESS)return false;
  VkShaderModuleCreateInfo sm{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};sm.codeSize=sizeof Vulkan_gdi_comp;sm.pCode=Vulkan_gdi_comp;
  VkShaderModule shader{};if(vkCreateShaderModule(device,&sm,nullptr,&shader)!=VK_SUCCESS)return false;
  VkComputePipelineCreateInfo cp{VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO};cp.layout=layout;cp.stage={VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO,nullptr,0,VK_SHADER_STAGE_COMPUTE_BIT,shader,"main",nullptr};
  auto result=vkCreateComputePipelines(device,VK_NULL_HANDLE,1,&cp,nullptr,&pipeline);vkDestroyShaderModule(device,shader,nullptr);
  if(result!=VK_SUCCESS)return false;
  VkDescriptorPoolSize ps{VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,1};
  VkDescriptorPoolCreateInfo dp{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};dp.maxSets=1;dp.poolSizeCount=1;dp.pPoolSizes=&ps;
  if(vkCreateDescriptorPool(device,&dp,nullptr,&descriptors)!=VK_SUCCESS)return false;
  VkDescriptorSetAllocateInfo ds{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};ds.descriptorPool=descriptors;ds.descriptorSetCount=1;ds.pSetLayouts=&set_layout;
  if(vkAllocateDescriptorSets(device,&ds,&set)!=VK_SUCCESS)return false;
  ready=true;
  __android_log_print(ANDROID_LOG_INFO,"Neo98GDI","Hardware ROP3 compute: %s",props.deviceName);
  return true;
 }
 bool ensure(VkDeviceSize bytes){
  if(mapped&&capacity>=bytes)return true;
  drop();
  if(bytes>props.limits.maxStorageBufferRange)return false;
  VkBufferCreateInfo bi{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};bi.size=bytes;bi.usage=VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
  if(vkCreateBuffer(device,&bi,nullptr,&buffer)!=VK_SUCCESS)return false;
  VkMemoryRequirements req{};vkGetBufferMemoryRequirements(device,buffer,&req);
  VkPhysicalDeviceMemoryProperties mp{};vkGetPhysicalDeviceMemoryProperties(physical,&mp);
  uint32_t type=~0u;
  const auto required=VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
  for(uint32_t i=0;i<mp.memoryTypeCount;++i)if((req.memoryTypeBits&(1u<<i))&&(mp.memoryTypes[i].propertyFlags&required)==required){
   if(type==~0u)type=i;
   if(mp.memoryTypes[i].propertyFlags&VK_MEMORY_PROPERTY_HOST_CACHED_BIT){type=i;break;}
  }
  if(type==~0u){drop();return false;}
  VkMemoryAllocateInfo ma{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};ma.allocationSize=req.size;ma.memoryTypeIndex=type;
  if(vkAllocateMemory(device,&ma,nullptr,&memory)!=VK_SUCCESS||vkBindBufferMemory(device,buffer,memory,0)!=VK_SUCCESS||
     vkMapMemory(device,memory,0,VK_WHOLE_SIZE,0,&mapped)!=VK_SUCCESS){drop();return false;}
  capacity=bytes;
  VkDescriptorBufferInfo db{buffer,0,capacity};
  VkWriteDescriptorSet write{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};write.dstSet=set;write.dstBinding=0;write.descriptorCount=1;write.descriptorType=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;write.pBufferInfo=&db;
  vkUpdateDescriptorSets(device,1,&write,0,nullptr);return true;
 }
 bool run(DibEng::Bitmap &dst,int dx,int dy,int w,int h,const DibEng::Bitmap *src,int sx,int sy,unsigned rop,const DibEng::Brush &brush){
  std::lock_guard<std::mutex> lock(mutex);
  if(!init())return false;
  size_t n=size_t(w)*h;
  if(n>16777216||!ensure((2*n+64)*4))return false;
  auto *data=static_cast<unsigned*>(mapped);
  const bool old=((rop^(rop>>1))&0x55)!=0;
  for(int y=0;y<h;++y){
   if(old)std::memcpy(data+size_t(y)*w,dst.bits+ptrdiff_t(dy+y)*dst.stride+dx*4,size_t(w)*4);
   if(src)std::memcpy(data+n+size_t(y)*w,src->bits+ptrdiff_t(sy+y)*src->stride+sx*4,size_t(w)*4);
  }
  if(brush.pattern)std::memcpy(data+2*n,brush.pattern,256);else std::fill_n(data+2*n,64,brush.color);
  uint32_t push[]{unsigned(w),unsigned(h),unsigned(dx),unsigned(dy),rop,unsigned(src!=nullptr),unsigned(old),unsigned(brush.pattern!=nullptr)};
  if(vkResetCommandBuffer(cmd,0)!=VK_SUCCESS)return false;
  VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};begin.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
  if(vkBeginCommandBuffer(cmd,&begin)!=VK_SUCCESS)return false;
  vkCmdBindPipeline(cmd,VK_PIPELINE_BIND_POINT_COMPUTE,pipeline);
  vkCmdBindDescriptorSets(cmd,VK_PIPELINE_BIND_POINT_COMPUTE,layout,0,1,&set,0,nullptr);
  vkCmdPushConstants(cmd,layout,VK_SHADER_STAGE_COMPUTE_BIT,0,32,push);
  vkCmdDispatch(cmd,(w+15)/16,(h+7)/8,1);
  VkMemoryBarrier barrier{VK_STRUCTURE_TYPE_MEMORY_BARRIER};barrier.srcAccessMask=VK_ACCESS_SHADER_WRITE_BIT;barrier.dstAccessMask=VK_ACCESS_HOST_READ_BIT;
  vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,VK_PIPELINE_STAGE_HOST_BIT,0,1,&barrier,0,nullptr,0,nullptr);
  if(vkEndCommandBuffer(cmd)!=VK_SUCCESS||vkResetFences(device,1,&fence)!=VK_SUCCESS)return false;
  VkSubmitInfo si{VK_STRUCTURE_TYPE_SUBMIT_INFO};si.commandBufferCount=1;si.pCommandBuffers=&cmd;
  if(vkQueueSubmit(queue,1,&si,fence)!=VK_SUCCESS)return false;
  if(vkWaitForFences(device,1,&fence,VK_TRUE,UINT64_MAX)!=VK_SUCCESS){ready=false;return false;}
  for(int y=0;y<h;++y)std::memcpy(dst.bits+ptrdiff_t(dy+y)*dst.stride+dx*4,data+size_t(y)*w,size_t(w)*4);
  if(++calls<=4)__android_log_print(ANDROID_LOG_INFO,"Neo98GDI","GPU ROP %02x: %dx%d, completed=%u",rop,w,h,calls);
  return true;
 }
};
Accelerator gpu;
thread_local bool bypass_gpu=false;
}
bool Blit(DibEng::Bitmap &d,int dx,int dy,int w,int h,const DibEng::Bitmap *s,int sx,int sy,unsigned index,const DibEng::Brush &b){
 // Large patterned raster work benefits most: small controls and fast native
 // memcpy/solid fills must not pay GPU dispatch and readback latency.
 if(bypass_gpu||d.depth!=32||!b.pattern||b.tile||size_t(w)*h<32768||w<16||h<8||
    (s&&(s->depth!=32||s->bits==d.bits)))return false;
 return gpu.run(d,dx,dy,w,h,s,sx,sy,index,b);
}
bool SelfTest(){
 constexpr int W=259,H=137;
 std::vector<unsigned> dst(W*H),src(W*H),ref(W*H);
 unsigned pattern[64]; for(unsigned i=0;i<64;++i)pattern[i]=0x9e3779b9u*i;
 DibEng::Bitmap d{reinterpret_cast<unsigned char*>(dst.data()),W,H,W*4,32};
 DibEng::Bitmap s{reinterpret_cast<unsigned char*>(src.data()),W,H,W*4,32};
 DibEng::Brush b{};b.pattern=pattern;
 for(unsigned op=0;op<256;++op){
  for(size_t i=0;i<dst.size();++i){dst[i]=ref[i]=unsigned(i*0x1020305u+op);src[i]=unsigned(i*0x7040301u)^~op;}
  for(int y=2;y<H-1;++y)for(int x=3;x<W-1;++x){
   size_t i=size_t(y)*W+x;
   ref[i]=DibEng::ApplyRop(op,src[size_t(y-1)*W+x-2],ref[i],pattern[(y&7)*8+(x&7)]);
  }
  if(!gpu.run(d,3,2,W-4,H-3,&s,1,1,op,b)||dst!=ref){
   __android_log_print(ANDROID_LOG_ERROR,"Neo98GDI","ROP3 pixel mismatch %02x",op);return false;
  }
 }
 __android_log_write(ANDROID_LOG_INFO,"Neo98GDI","PASS: all 256 ROP3 operations, exact pixels and untouched borders");
 // Time real driver entry (CPU fallback vs GPU including staging/readback).
 for(int width : {256,512,800,1280}) {
  int height=width*3/4; std::vector<unsigned> a(size_t(width)*height), c(a.size());
  DibEng::Bitmap aa{reinterpret_cast<unsigned char*>(a.data()),width,height,width*4,32};
  DibEng::Bitmap cc{reinterpret_cast<unsigned char*>(c.data()),width,height,width*4,32};
  for(unsigned op : {0xf0u,0x5au,0xcau}) {
   const DibEng::Bitmap *source=op==0xca?&cc:nullptr;
   auto clock=[](){return std::chrono::steady_clock::now();};
   auto measure=[&](bool usegpu){
    bypass_gpu=!usegpu;
    double total=0;
    for(int i=0;i<25;++i){auto start=clock();
     if(!DibEng::BitBlt(aa,0,0,width,height,source,0,0,op<<16,b))return -1.0;
     if(i>=5)total+=std::chrono::duration<double,std::micro>(clock()-start).count();
    }
    return total/20;
   };
   double cpu=measure(false),vulkan=measure(true);bypass_gpu=false;
   __android_log_print(ANDROID_LOG_INFO,"Neo98GDI","Timing %dx%d ROP %02x CPU %.1f us GPU %.1f us",width,height,op,cpu,vulkan);
  }
 }
 return true;
}
}