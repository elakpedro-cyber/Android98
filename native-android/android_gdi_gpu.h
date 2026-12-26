// SPDX-License-Identifier: GPL-2.0-or-later
#pragma once
#include "dibeng.h"
namespace AndroidGdi {
// Called only after clipping; software pixels remain authoritative on return.
// Supports 32-bit patterned ROPs. Other formats and tiny blits stay native ARM.
bool Blit(DibEng::Bitmap&, int dx,int dy,int w,int h,const DibEng::Bitmap*,int sx,int sy,
          unsigned index,const DibEng::Brush&);
bool SelfTest();
}