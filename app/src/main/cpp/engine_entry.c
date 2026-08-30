#include <dlfcn.h>
#include <jni.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <errno.h>
#include <sys/stat.h>
#include <unistd.h>
#include <android/log.h>

#define LOG_TAG "AYC3DBG"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

/* GNU libstdc++ pre-C++11 COW std::string (used by libgame.so: ERKSs). */
typedef struct {
    char *p;
} GnustlString;

typedef struct {
    size_t length;
    size_t capacity;
    int refcount;
} GnustlRep;

typedef void *(*GetInstanceFn)(void);
typedef unsigned char (*StartupFromFn)(void *thiz, const GnustlString *path);

static GnustlString make_string(const char *utf8) {
    GnustlString s;
    size_t n = strlen(utf8);
    GnustlRep *rep = (GnustlRep *) malloc(sizeof(GnustlRep) + n + 1);
    if (!rep) {
        s.p = NULL;
        return s;
    }
    rep->length = n;
    rep->capacity = n;
    /* leaked: game may copy the string; do not free */
    rep->refcount = -1;
    memcpy(rep + 1, utf8, n + 1);
    s.p = (char *) (rep + 1);
    return s;
}

static int fill_parent_dir(const char *path, char *dir, size_t dirsz) {
    const char *slash = strrchr(path, '/');
    if (!slash) {
        snprintf(dir, dirsz, ".");
        return 0;
    }
    if (slash == path) {
        snprintf(dir, dirsz, "/");
        return 0;
    }
    size_t n = (size_t) (slash - path);
    if (n >= dirsz) {
        return -1;
    }
    memcpy(dir, path, n);
    dir[n] = 0;
    return 0;
}

/* Engine turns startup paths into file://. + path (leading '/' dropped), so
 * process CWD must be "/" while calling startupFrom. After success, move CWD
 * to the game folder so savedata/ and plugins resolve. "." is not a valid
 * startupFrom argument. */
static unsigned char call_startup(StartupFromFn startupFrom, void *scene, const char *arg) {
    GnustlString str = make_string(arg);
    if (!str.p) {
        return 0;
    }
    unsigned char ok = startupFrom(scene, &str);
    LOGI("startupFrom arg=%s returned %d", arg, (int) ok);
    return ok;
}

JNIEXPORT jboolean JNICALL
Java_org_tvp_kirikiri2_EngineEntry_nativeStartupFrom(JNIEnv *env, jclass cls, jstring jpath, jstring jsave) {
    (void) cls;
    if (!jpath) {
        return JNI_FALSE;
    }
    const char *path = (*env)->GetStringUTFChars(env, jpath, NULL);
    if (!path || !path[0]) {
        if (path) {
            (*env)->ReleaseStringUTFChars(env, jpath, path);
        }
        return JNI_FALSE;
    }
    const char *saveDir = NULL;
    if (jsave) {
        saveDir = (*env)->GetStringUTFChars(env, jsave, NULL);
    }

    LOGI("nativeStartupFrom path=%s save=%s", path, saveDir ? saveDir : "");

    GetInstanceFn getInstance = (GetInstanceFn) dlsym(RTLD_DEFAULT, "_ZN12TVPMainScene11GetInstanceEv");
    StartupFromFn startupFrom = (StartupFromFn) dlsym(RTLD_DEFAULT, "_ZN12TVPMainScene11startupFromERKSs");
    if (!getInstance || !startupFrom) {
        void *game = dlopen("libgame.so", RTLD_NOLOAD | RTLD_NOW);
        if (!game) {
            game = dlopen("libgame.so", RTLD_NOW);
        }
        if (game) {
            if (!getInstance) {
                getInstance = (GetInstanceFn) dlsym(game, "_ZN12TVPMainScene11GetInstanceEv");
            }
            if (!startupFrom) {
                startupFrom = (StartupFromFn) dlsym(game, "_ZN12TVPMainScene11startupFromERKSs");
            }
        }
        LOGI("dlsym get=%p startup=%p", getInstance, startupFrom);
    }
    if (!getInstance || !startupFrom) {
        LOGI("dlsym missing get=%p startup=%p", getInstance, startupFrom);
        (*env)->ReleaseStringUTFChars(env, jpath, path);
        if (saveDir) {
            (*env)->ReleaseStringUTFChars(env, jsave, saveDir);
        }
        return JNI_FALSE;
    }

    void *scene = getInstance();
    if (!scene) {
        LOGI("GetInstance null");
        (*env)->ReleaseStringUTFChars(env, jpath, path);
        if (saveDir) {
            (*env)->ReleaseStringUTFChars(env, jsave, saveDir);
        }
        return JNI_FALSE;
    }

    struct stat st;
    char gameDir[4096];
    gameDir[0] = 0;
    if (stat(path, &st) == 0) {
        if (S_ISDIR(st.st_mode)) {
            snprintf(gameDir, sizeof(gameDir), "%s", path);
        } else if (fill_parent_dir(path, gameDir, sizeof(gameDir)) != 0) {
            gameDir[0] = 0;
        }
        LOGI("stat ok mode=%o size=%lld isdir=%d", (unsigned) st.st_mode,
             (long long) st.st_size, S_ISDIR(st.st_mode) ? 1 : 0);
    } else {
        LOGI("stat failed errno=%d path=%s", errno, path);
    }

    if (chdir("/") != 0) {
        LOGI("chdir / failed errno=%d", errno);
    }

    unsigned char ok = call_startup(startupFrom, scene, path);
    (*env)->ReleaseStringUTFChars(env, jpath, path);

    /* Keep CWD in the game folder so data.xp3 / plugins resolve.
     * Phone-local saves go through gameDir/savedata → Youming/saves/... */
    if (ok && gameDir[0] && chdir(gameDir) != 0) {
        LOGI("chdir gameDir failed errno=%d dir=%s", errno, gameDir);
    }
    if (saveDir) {
        (*env)->ReleaseStringUTFChars(env, jsave, saveDir);
    }
    return ok ? JNI_TRUE : JNI_FALSE;
}
