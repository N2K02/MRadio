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

// Batch locally learned numeric weights: no station IDs or audio content.
extern uint8_t mradio_habit_predict(const double*,const int32_t*,size_t,size_t,uint8_t,double*);
JNIEXPORT jdoubleArray JNICALL Java_com_mradio_app_NativeListeningModel_predictNative(
    JNIEnv*env,jobject self,jdoubleArray rows,jintArray eligible,jint hour,jboolean weekend){
    (void)self;
    if(!rows||!eligible||hour<0||hour>=24)return NULL;
    jsize n=(*env)->GetArrayLength(env,eligible);
    if(n<1||n>41||(*env)->GetArrayLength(env,rows)!=n*48)return NULL;
    double values[41*48],out[2];int32_t mask[41];
    (*env)->GetDoubleArrayRegion(env,rows,0,n*48,values);
    (*env)->GetIntArrayRegion(env,eligible,0,n,mask);
    if((*env)->ExceptionCheck(env)||!mradio_habit_predict(values,mask,n,hour,weekend!=JNI_FALSE,out))return NULL;
    jdoubleArray result=(*env)->NewDoubleArray(env,2);
    if(result)(*env)->SetDoubleArrayRegion(env,result,0,2,out);
    return result;
}
extern int32_t mradio_habit_learn(double*,size_t,size_t,size_t,double,double,uint8_t,int32_t*);
JNIEXPORT jintArray JNICALL Java_com_mradio_app_NativeListeningModel_learnNative(
    JNIEnv*env,jobject self,jdoubleArray rows,jint count,jint target,jint slot,jdouble minutes,jdouble factor,jboolean fade){
    (void)self;
    if(!rows||count<=0||count>41||target<0||target>=count||slot<0||slot>=48||
       (*env)->GetArrayLength(env,rows)!=count*48)return NULL;
    double values[41*48];int32_t out[41];
    (*env)->GetDoubleArrayRegion(env,rows,0,count*48,values);
    if((*env)->ExceptionCheck(env))return NULL;
    int32_t used=mradio_habit_learn(values,count,target,slot,minutes,factor,fade!=JNI_FALSE,out);
    if(used<1||used>40)return NULL;
    jintArray result=(*env)->NewIntArray(env,used);
    if(!result)return NULL;
    (*env)->SetIntArrayRegion(env,result,0,used,out);
    if((*env)->ExceptionCheck(env))return NULL;
    (*env)->SetDoubleArrayRegion(env,rows,0,count*48,values);
    return (*env)->ExceptionCheck(env)?NULL:result;
}

extern int32_t mradio_station_filter(const uint16_t*,size_t,const int32_t*,const int32_t*,size_t,const uint16_t*,size_t,int32_t*);
JNIEXPORT jintArray JNICALL Java_com_mradio_app_NativeStationIndex_filterNative(
    JNIEnv*env,jobject self,jstring tags,jintArray offsets,jintArray exclude,jstring genre){
    (void)self;
    if(!tags||!offsets||!exclude||!genre)return NULL;
    jsize n=(*env)->GetArrayLength(env,exclude);
    jsize len=(*env)->GetStringLength(env,tags),g=(*env)->GetStringLength(env,genre);
    if(n<1||n>4096||len>1048576||g>128||(*env)->GetArrayLength(env,offsets)!=n+1)return NULL;
    int32_t index[4097],skip[4096],out[4096];
    (*env)->GetIntArrayRegion(env,offsets,0,n+1,index);
    (*env)->GetIntArrayRegion(env,exclude,0,n,skip);
    if((*env)->ExceptionCheck(env))return NULL;
    const jchar* t=(*env)->GetStringChars(env,tags,NULL);
    if(!t)return NULL;
    const jchar* q=(*env)->GetStringChars(env,genre,NULL);
    if(!q){(*env)->ReleaseStringChars(env,tags,t);return NULL;}
    int32_t used=mradio_station_filter((const uint16_t*)t,len,index,skip,n,(const uint16_t*)q,g,out);
    (*env)->ReleaseStringChars(env,genre,q);(*env)->ReleaseStringChars(env,tags,t);
    if(used<0||used>n)return NULL;
    jintArray result=(*env)->NewIntArray(env,used);
    if(result&&used)(*env)->SetIntArrayRegion(env,result,0,used,out);
    return result;
}

extern int32_t radio_focus_event(uint8_t, uint8_t, uint8_t, uint8_t);
JNIEXPORT jint JNICALL Java_com_mradio_app_NativePcm_focusEvent(
    JNIEnv *env, jclass cls, jboolean requested, jboolean transient, jboolean clear, jboolean tracked) {
    (void)env; (void)cls;
    return radio_focus_event(requested, transient, clear, tracked);
}


extern int64_t radio_live_start(int64_t,int64_t,int64_t,int64_t);
JNIEXPORT jlong JNICALL Java_com_mradio_app_NativePcm_liveStartNative(
    JNIEnv *env, jclass cls, jlong waiting, jlong now, jlong buffered, jlong required) {
    (void)env; (void)cls;
    return radio_live_start(waiting,now,buffered,required);
}
extern int32_t radio_live_rejoin(int64_t,uint8_t);
JNIEXPORT jint JNICALL Java_com_mradio_app_NativePcm_liveRejoinNative(
    JNIEnv *env, jclass cls, jlong paused, jboolean transient) {
    (void)env; (void)cls;
    return radio_live_rejoin(paused,transient!=JNI_FALSE);
}


extern int64_t radio_shared_link(const uint16_t*,size_t,uint8_t);
JNIEXPORT jlong JNICALL Java_com_mradio_app_NativePcm_sharedLinkNative(
    JNIEnv*env,jclass cls,jstring input,jint kind){
    (void)cls;
    if(!input||kind<0||kind>1)return -2;
    jsize n=(*env)->GetStringLength(env,input);
    if(n<0||n>65536)return -2;
    if(n==0)return -1;
    const jchar*data=(*env)->GetStringChars(env,input,NULL);
    if(!data)return -2;
    jlong result=radio_shared_link((const uint16_t*)data,(size_t)n,(uint8_t)kind);
    (*env)->ReleaseStringChars(env,input,data);
    return result;
}
