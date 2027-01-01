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
