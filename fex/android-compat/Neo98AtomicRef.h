// SPDX-License-Identifier: MIT
#pragma once
#include <atomic>
namespace Neo98Compat {
template<class T> struct AtomicRef {
 T *p;
 explicit AtomicRef(T &v):p(&v){}
 static int order(std::memory_order m){switch(m){case std::memory_order_relaxed:return __ATOMIC_RELAXED;case std::memory_order_consume:return __ATOMIC_CONSUME;case std::memory_order_acquire:return __ATOMIC_ACQUIRE;case std::memory_order_release:return __ATOMIC_RELEASE;case std::memory_order_acq_rel:return __ATOMIC_ACQ_REL;default:return __ATOMIC_SEQ_CST;}}
 T load(std::memory_order m=std::memory_order_seq_cst)const{return __atomic_load_n(p,order(m));}
 void store(T v,std::memory_order m=std::memory_order_seq_cst)const{__atomic_store_n(p,v,order(m));}
 T exchange(T v,std::memory_order m=std::memory_order_seq_cst)const{return __atomic_exchange_n(p,v,order(m));}
 bool compare_exchange_strong(T &e,T v,std::memory_order success,std::memory_order failure)const{return __atomic_compare_exchange_n(p,&e,v,false,order(success),order(failure));}
 bool compare_exchange_strong(T &e,T v,std::memory_order m=std::memory_order_seq_cst)const{return compare_exchange_strong(e,v,m,m==std::memory_order_release?std::memory_order_relaxed:m==std::memory_order_acq_rel?std::memory_order_acquire:m);}
 bool compare_exchange_weak(T &e,T v,std::memory_order success,std::memory_order failure)const{return __atomic_compare_exchange_n(p,&e,v,true,order(success),order(failure));}
 T fetch_add(T v,std::memory_order m=std::memory_order_seq_cst)const{return __atomic_fetch_add(p,v,order(m));}
 T fetch_sub(T v,std::memory_order m=std::memory_order_seq_cst)const{return __atomic_fetch_sub(p,v,order(m));}
 T fetch_and(T v,std::memory_order m=std::memory_order_seq_cst)const{return __atomic_fetch_and(p,v,order(m));}
 T fetch_or(T v,std::memory_order m=std::memory_order_seq_cst)const{return __atomic_fetch_or(p,v,order(m));}
 T fetch_xor(T v,std::memory_order m=std::memory_order_seq_cst)const{return __atomic_fetch_xor(p,v,order(m));}
};
}