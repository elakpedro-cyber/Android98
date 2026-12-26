/* SPDX-License-Identifier: GPL-2.0-or-later */
/* Tiny freestanding compiler helpers. No MSVCRT dependency for the probes. */
#include <stddef.h>
void *memset(void *p,int value,size_t n)
{
    unsigned char *q=p;while(n--)*q++=(unsigned char)value;return p;
}
void *memcpy(void *p,const void *q,size_t n)
{
    unsigned char *d=p;const unsigned char *s=q;while(n--)*d++=*s++;return p;
}
void *memmove(void *p,const void *q,size_t n)
{
    unsigned char *d=p;const unsigned char *s=q;
    if(d<s)while(n--)*d++=*s++;else{d+=n;s+=n;while(n--)*--d=*--s;}return p;
}
