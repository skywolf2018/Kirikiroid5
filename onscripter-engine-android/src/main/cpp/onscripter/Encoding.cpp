/* -*- C++ -*-
 *
 *  Encoding.cpp - Character encoding handler
 *
 *  Copyright (c) 2019-2020 Ogapee. All rights reserved.
 *
 *  ogapee@aqua.dti2.ne.jp
 */

#include "Encoding.h"

extern unsigned short convSJIS2UTF16(unsigned short in);
extern unsigned short convUTF8ToUTF16(const char** src);
#ifdef ENABLE_CHINESE
extern unsigned short convGBK2UTF16(unsigned short in);

static bool isGbkChinesePair(const char* text)
{
    int n = ((unsigned char)text[0] << 8) | (unsigned char)text[1];
    if (n >= 0xb040 && n <= 0xf7fe)
        return (unsigned char)text[1] >= 0x40 && (unsigned char)text[1] <= 0xFE;
    if ((n >= 0xaa40 && n <= 0xafa0) || (n >= 0xf840 && n <= 0xfca0))
        return (unsigned char)text[1] >= 0x40 && (unsigned char)text[1] <= 0xA0;
    if (n < 0xaa40) {
        if (n >= 0xa1a1 && n <= 0xa6d8)
            return (unsigned char)text[1] >= 0xA1;
        if ((n >= 0xa840 && n <= 0xa8e9) || (n >= 0xa940 && n <= 0xa954))
            return true;
    }
    return false;
}
#endif

int Encoding::active_code = Encoding::CODE_CP932;

Encoding::Encoding()
{
#if defined(ANDROID) && defined(ENABLE_CHINESE)
    code = CODE_GBK;
#else
    code = CODE_CP932;
#endif
    active_code = code;
}

Encoding::~Encoding()
{
}

void Encoding::setEncoding(int code)
{
    this->code = code;
    active_code = code;
}

bool Encoding::isTwoByte(unsigned char ch)
{
    if (active_code == CODE_UTF8)
        return ch >= 0xc0;
    if (active_code == CODE_GBK)
        return (ch & 0x80) != 0;
    return (ch & 0xe0) == 0xe0 || (ch & 0xe0) == 0x80;
}

int Encoding::getBytes(unsigned char ch, int code)
{
    if (code == -1) code = this->code;

    if (code == CODE_GBK) {
        if (ch & 0x80) return 2;
        return 1;
    }
    if (code == CODE_CP932) {
        if ((ch & 0xe0) == 0xe0 || (ch & 0xe0) == 0x80) return 2;
    }
    else {
        if (0 <= ch && ch < 0x80) return 1;
        if (0xc0 <= ch && ch < 0xe0) return 2;
        if (0xe0 <= ch && ch < 0xf0) return 3;
        if (0xf0 <= ch && ch < 0xf8) return 4;
    }

    return 1;
}

int Encoding::getNum(const unsigned char* buf)
{
    int n = 0;

    while (buf[0] != 0) {
        int n2 = getBytes(buf[0]);
        n++;
        if (n2 > 1) n++;
        buf += n2;
    }

    return n;
}

char Encoding::getTextMarker()
{
    if (code == CODE_UTF8)
        return '^';

    return '`';
}

unsigned short Encoding::getUTF16(const char* text, int code)
{
    unsigned short unicode = 0;

    if (code == -1) code = this->code;

    if (code == CODE_GBK) {
#ifdef ENABLE_CHINESE
        if (((unsigned char)text[0] & 0x80) == 0) {
            unicode = (unsigned char)text[0];
        }
        else if (isGbkChinesePair(text)) {
            unsigned index = ((unsigned char*)text)[0];
            index = index << 8 | ((unsigned char*)text)[1];
            unicode = convGBK2UTF16((unsigned short)index);
            if (unicode == 0)
                code = CODE_CP932;
        }
        else {
            code = CODE_CP932;
        }
#else
        code = CODE_CP932;
#endif
    }
    if (code == CODE_CP932) {
        if ((text[0] & 0xe0) == 0xe0 || (text[0] & 0xe0) == 0x80) {
            unsigned index = ((unsigned char*)text)[0];
            index = index << 8 | ((unsigned char*)text)[1];
            unicode = convSJIS2UTF16(index);
        }
        else {
            if ((text[0] & 0xe0) == 0xa0 || (text[0] & 0xe0) == 0xc0)
                unicode = ((unsigned char*)text)[0] - 0xa0 + 0xff60;
            else
                unicode = text[0];
        }
    }
    else if (code == CODE_UTF8) {
        unicode = convUTF8ToUTF16(&text);
    }

    return unicode;
}
