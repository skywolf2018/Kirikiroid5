# -*- coding: utf-8 -*-
"""Copy official ONScripter 20230825 kernel into AYC3, keep Android JNI glue."""
import os
import shutil

ROOT = os.path.dirname(os.path.abspath(__file__))
OURS = os.path.normpath(os.path.join(ROOT, "..", "onscripter-engine-android", "src", "main", "cpp", "onscripter"))
UP = os.path.join(ROOT, "onscripter")
BACKUP = os.path.join(ROOT, "ours-backup")

KEEP = {
    "onscripter_main.cpp",
    "backtrace.cpp",
    "backtrace.h",
    "gbk2utf.cpp",
    "kr2utf.cpp",
    "jni_helper.h",
    "MenuText.h",
    "MenuText_UTF8.h",
    "ONScripter_log.h",
    "ScriptDecoder.cpp",
    "ScriptDecoder.h",
    "ScriptException.cpp",
    "ScriptException.h",
    "utf8_decode.h",
    "conv_shared.cpp",
}

JNI_INCLUDES = """
#ifdef ANDROID
#include <android/log.h>
#include "jni_helper.h"
#include "ScriptException.h"
#endif
"""

JNI_CLASS = r'''
#ifdef ANDROID
static const char* MESSAGE_SAVE_EXIST;
static const char* MESSAGE_SAVE_EMPTY;
static const char* MESSAGE_SAVE_CONFIRM;
static const char* MESSAGE_LOAD_CONFIRM;
static const char* MESSAGE_RESET_CONFIRM;
static const char* MESSAGE_END_CONFIRM;
static const char* MESSAGE_YES;
static const char* MESSAGE_NO;
static const char* MESSAGE_OK;
static const char* MESSAGE_CANCEL;

private:
    typedef enum {
        ANDROID_MSG_AUTO_MODE = 1,
        ANDROID_MSG_SKIP_MODE = 2,
        ANDROID_MSG_SINGLE_PAGE_MODE = 3,
        ANDROID_MSG_CORRUPT_SAVE_FILE = 4,
    } MessageType_t;

public:
    static JavaVM *JNI_VM;
    static jobject JavaONScripter;
    static jmethodID JavaPlayVideo;
    static jmethodID JavaReceiveMessage;
    static jmethodID JavaSendException;
    static jmethodID JavaSendReady;
    static jmethodID JavaOnLoadFile;
    static jmethodID JavaOnFinish;
    static jmethodID JavaGetFD;
    static jmethodID JavaGetStat;
    static jmethodID JavaMkdir;
    static jclass JavaONScripterClass;

    static void setJavaEnv(JNIEnv * jniEnv, jobject thiz) {
        if (JavaONScripter) {
            jniEnv->DeleteGlobalRef(JavaONScripter);
            JavaONScripter = NULL;
        }
        if (JavaONScripterClass) {
            jniEnv->DeleteGlobalRef(JavaONScripterClass);
            JavaONScripterClass = NULL;
        }
        JavaONScripter = jniEnv->NewGlobalRef(thiz);
        JavaONScripterClass = (jclass)jniEnv->NewGlobalRef(jniEnv->GetObjectClass(JavaONScripter));
        JavaPlayVideo = jniEnv->GetMethodID(JavaONScripterClass, "playVideo", "(Ljava/lang/String;ZZ)V");
        JavaReceiveMessage = jniEnv->GetStaticMethodID(JavaONScripterClass,"receiveMessageFromNDK", "(IZ)V");
        JavaOnLoadFile = jniEnv->GetMethodID(JavaONScripterClass,"onLoadFile", "(Ljava/lang/String;Ljava/lang/String;)V");
        JavaOnFinish = jniEnv->GetMethodID(JavaONScripterClass,"onFinish", "()V");
        JavaGetFD = jniEnv->GetMethodID(JavaONScripterClass, "getFD", "(Ljava/lang/String;I)I");
        JavaGetStat = jniEnv->GetMethodID(JavaONScripterClass, "getStat", "(Ljava/lang/String;)J");
        JavaMkdir = jniEnv->GetMethodID(JavaONScripterClass, "mkdir", "(Ljava/lang/String;)I");
        JavaSendException = jniEnv->GetMethodID(JavaONScripterClass,"receiveException",
            "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
        JavaSendReady = jniEnv->GetMethodID(JavaONScripterClass, "receiveReady", "()V");
    }

    static double Sentence_font_scale;
    void invalidateSentenceFontSize() {
        sentence_font.size_invalidated = true;
    }
    int getSentenceFontSize() {
        return sentence_font.og_font_size_xy[1];
    }
    static bool Use_java_io;
    void enableHQAudio();
    void setMenuLanguage(const char* languageStr);
    void sendException(ScriptException& exception);
    void sendReady();
    void sendUserMessage(MessageType_t type);
    void sendLoadFileEvent(char* filepath);
    void startAndloadSaveFile(int no);
    void requestSystemCall(int mode);
    void saveGlovalData();
#endif
'''


def main():
    if os.path.isdir(BACKUP):
        shutil.rmtree(BACKUP)
    shutil.copytree(OURS, BACKUP)
    copied = []
    for name in os.listdir(UP):
        if not (name.endswith(".cpp") or name.endswith(".h")):
            continue
        if name in KEEP:
            continue
        shutil.copy2(os.path.join(UP, name), os.path.join(OURS, name))
        copied.append(name)
    print("copied", len(copied), "official files")

    # BaseReader: add stat_ons
    br = os.path.join(OURS, "BaseReader.h")
    text = open(br, encoding="utf-8", errors="replace").read()
    if "stat_ons" not in text:
        text = text.replace(
            '#define mkdir mkdir_ons\n#endif',
            '#define mkdir mkdir_ons\n'
            'extern "C" int stat_ons(const char *str, struct stat * buf);\n'
            '#include "ONScripter_log.h"\n'
            '#endif',
        )
        open(br, "w", encoding="utf-8", newline="\n").write(text)
        print("patched BaseReader.h")

    # ONScripter.h JNI
    oh = os.path.join(OURS, "ONScripter.h")
    text = open(oh, encoding="utf-8", errors="replace").read()
    if "jni_helper.h" not in text:
        text = text.replace('#include <SDL_mixer.h>\n', '#include <SDL_mixer.h>\n' + JNI_INCLUDES)
        text = text.replace(
            "class ONScripter : public ScriptParser {\npublic:",
            "class ONScripter : public ScriptParser {\npublic:" + JNI_CLASS,
        )
        # font helpers after getNumberFromBuffer
        helper = '''
#ifdef ANDROID
    void setSentenceFontParamters(int sizeX, int sizeY) {
        sentence_font.setFontParametersForScaling(sizeX, sizeY, Sentence_font_scale);
    }
    void setSentenceFontParamters(int sizeX, int sizeY, int spacingX, int spacingY) {
        sentence_font.setFontParametersForScaling(sizeX, sizeY, spacingX, spacingY, Sentence_font_scale);
    }
    void updateSentenceFontSizes() {
        sentence_font.updateFontScaling(Sentence_font_scale);
    }
    void reassureSentenceFontSize() {
        if (sentence_font.size_invalidated) {
            sentence_font.size_invalidated = false;
            updateSentenceFontSizes();
            if (!sentence_font.openFont(font_file, screen_ratio1, screen_ratio2)) {
                quit();
                errorAndExit("can't open font file: %s\\n", font_file);
            }
        }
    }
    bool audio_high_quality;
#endif
'''
        if "int getNumberFromBuffer" in text:
            idx = text.find("int getNumberFromBuffer")
            end = text.find(";", idx)
            text = text[: end + 1] + helper + text[end + 1 :]
        open(oh, "w", encoding="utf-8", newline="\n").write(text)
        print("patched ONScripter.h")

    # ScriptHandler.h decoder
    sh = os.path.join(OURS, "ScriptHandler.h")
    text = open(sh, encoding="utf-8", errors="replace").read()
    if "ScriptDecoder.h" not in text:
        text = text.replace('#include "Encoding.h"\n',
                            '#include "Encoding.h"\n#include "ScriptDecoder.h"\n#include "ScriptException.h"\n'
                            '#ifdef ANDROID\n#include "MenuText.h"\n#endif\n'
                            '#ifdef ENABLE_ENGLISH\n#define ENABLE_1BYTE_CHAR\n#define FORCE_1BYTE_CHAR\n#endif\n')
        # add decoder member near Encoding enc
        text = text.replace("    Encoding enc;\n", "    Encoding enc;\n    ScriptDecoder* decoder;\n")
        open(sh, "w", encoding="utf-8", newline="\n").write(text)
        print("patched ScriptHandler.h")

    # FontInfo.h scaling fields
    fh = os.path.join(OURS, "FontInfo.h")
    text = open(fh, encoding="utf-8", errors="replace").read()
    if "og_font_size_xy" not in text:
        text = text.replace(
            "    Encoding* enc; // encoding\n",
            "    Encoding* enc; // encoding\n"
            "#ifdef ANDROID\n"
            "    int og_font_size_xy[2];\n"
            "    int og_num_xy[2];\n"
            "    int spacing_xy[2];\n"
            "    bool size_invalidated;\n"
            "    void setFontParametersForScaling(int sizeX, int sizeY, double scale);\n"
            "    void setFontParametersForScaling(int sizeX, int sizeY, int spacingX, int spacingY, double scale);\n"
            "    void updateFontScaling(double scale);\n"
            "    void updateFontScaling(int numX, int numY, double scale);\n"
            "#endif\n"
            "#ifdef ENABLE_ENGLISH\n"
            "    int advance_position;\n"
            "    void addProportionalCharacterAdvance(int advance);\n"
            "    void addMonospacedCharacterAdvance();\n"
            "    bool willBeEndOfLine(int lookAheadAdvance, int margin=0);\n"
            "#endif\n",
        )
        open(fh, "w", encoding="utf-8", newline="\n").write(text)
        print("patched FontInfo.h")

    print("done")


if __name__ == "__main__":
    main()
