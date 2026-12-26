package org.neo98.android;

final class GuestInput {
    private GuestInput() {}
    static int[] pointer(float sx,float sy,int viewW,int viewH,int guestW,int guestH) {
        if(viewW<=0 || viewH<=0 || guestW<=0 || guestH<=0) return null;
        float scale=Math.min((float)viewW/guestW,(float)viewH/guestH);
        float x0=(viewW-guestW*scale)/2f, y0=(viewH-guestH*scale)/2f;
        int x=Math.max(0,Math.min(guestW-1,(int)((sx-x0)/scale)));
        int y=Math.max(0,Math.min(guestH-1,(int)((sy-y0)/scale)));
        return new int[]{x,y};
    }
    static int printableVk(int ch) {
        if(ch>='a'&&ch<='z') return ch-'a'+'A';
        if((ch>='A'&&ch<='Z')||(ch>='0'&&ch<='9')||ch==' ') return ch;
        switch(ch) {
            case ')':return '0'; case '!':return '1'; case '@':return '2'; case '#':return '3';
            case '$':return '4'; case '%':return '5'; case '^':return '6'; case '&':return '7';
            case '*':return '8'; case '(':return '9';
            case ';':case ':':return 0xba; case '=':case '+':return 0xbb;
            case ',':case '<':return 0xbc; case '-':case '_':return 0xbd;
            case '.':case '>':return 0xbe; case '/':case '?':return 0xbf;
            case '`':case '~':return 0xc0; case '[':case '{':return 0xdb;
            case '\\':case '|':return 0xdc; case ']':case '}':return 0xdd;
            case '\'':case '"':return 0xde;
            default:return 0;
        }
    }
}
