// Direct-buffer bridge. Copy only 9 floats of managed state; PCM is not
// copied to arrays or retained. Validate both capacities and overlap.
#include <jni.h>
#include <stdint.h>
#include <stddef.h>
extern uint8_t mradio_pcm_process(const uint8_t*,uint8_t*,size_t,uint32_t,uint8_t,uint8_t,float*);
JNIEXPORT jboolean JNICALL Java_com_mradio_app_NativePcm_processDirect(
    JNIEnv* env,jclass clazz,jobject input,jint at,jobject output,jint dest,jint count,
    jint channels,jboolean floating,jboolean enabled,jfloatArray snapshot) {
    (void)clazz;
    if(!input||!output||!snapshot||count<=0||count>1048576||at<0||dest<0||
       channels<1||channels>2||(*env)->GetArrayLength(env,snapshot)!=9) return JNI_FALSE;
    jlong in_cap=(*env)->GetDirectBufferCapacity(env,input);
    jlong out_cap=(*env)->GetDirectBufferCapacity(env,output);
    if(in_cap<0||out_cap<0||(jlong)at+count>in_cap||(jlong)dest+count>out_cap)return JNI_FALSE;
    uint8_t* in=(*env)->GetDirectBufferAddress(env,input);
    uint8_t* out=(*env)->GetDirectBufferAddress(env,output);
    if(!in||!out)return JNI_FALSE;
    float state[9];
    (*env)->GetFloatArrayRegion(env,snapshot,0,9,state);
    if((*env)->ExceptionCheck(env))return JNI_FALSE;
    if(!mradio_pcm_process(in+at,out+dest,count,channels,floating!=JNI_FALSE,enabled!=JNI_FALSE,state))
        return JNI_FALSE;
    (*env)->SetFloatArrayRegion(env,snapshot,0,9,state);
    return (*env)->ExceptionCheck(env)?JNI_FALSE:JNI_TRUE;
}

extern int32_t mradio_playlist_scan(const uint16_t*,size_t,int32_t*,size_t);
JNIEXPORT jintArray JNICALL Java_com_mradio_app_NativePlaylist_scan(
    JNIEnv* env,jclass clazz,jstring input) {
    (void)clazz;
    if (!input) return NULL;
    jsize n=(*env)->GetStringLength(env,input);
    if(n<0||n>200000)return NULL;
    const jchar* data=(*env)->GetStringChars(env,input,NULL);
    if(!data)return NULL;
    int32_t offsets[501*4];
    int32_t used=mradio_playlist_scan((const uint16_t*)data,(size_t)n,offsets,501*4);
    (*env)->ReleaseStringChars(env,input,data);
    if(used<0||used>501*4||used%4)return NULL;
    jintArray result=(*env)->NewIntArray(env,used);
    if(result&&used)(*env)->SetIntArrayRegion(env,result,0,used,offsets);
    return result;
}

extern int32_t mradio_directory_scan(const uint16_t*,size_t,int32_t*,size_t);
JNIEXPORT jintArray JNICALL Java_com_mradio_app_DirectoryRecords_scan(
    JNIEnv* env,jclass clazz,jstring input) {
    (void)clazz;
    if(!input)return NULL;
    jsize n=(*env)->GetStringLength(env,input);
    if(n<=0||n>2097152)return NULL;
    const jchar* data=(*env)->GetStringChars(env,input,NULL);
    if(!data)return NULL;
    int32_t offsets[4096*2];
    int32_t used=mradio_directory_scan((const uint16_t*)data,(size_t)n,offsets,4096*2);
    (*env)->ReleaseStringChars(env,input,data);
    if(used<0||used>4096*2||used%2)return NULL;
    jintArray result=(*env)->NewIntArray(env,used);
    if(result&&used)(*env)->SetIntArrayRegion(env,result,0,used,offsets);
    return result;
}

extern int32_t mradio_directory_project(const uint16_t*,size_t,int32_t*,size_t);
JNIEXPORT jintArray JNICALL Java_com_mradio_app_DirectoryRecords_project(
    JNIEnv* env,jclass clazz,jstring input) {
    (void)clazz;
    if(!input)return NULL;
    jsize n=(*env)->GetStringLength(env,input);
    if(n<=0||n>2097152)return NULL;
    const jchar* data=(*env)->GetStringChars(env,input,NULL);
    if(!data)return NULL;
    int32_t offsets[512*21]={0};
    int32_t used=mradio_directory_project((const uint16_t*)data,(size_t)n,offsets,512*21);
    (*env)->ReleaseStringChars(env,input,data);
    if(used<0||used>512*21||used%21)return NULL;
    jintArray result=(*env)->NewIntArray(env,used);
    if(result&&used)(*env)->SetIntArrayRegion(env,result,0,used,offsets);
    return result;
}
