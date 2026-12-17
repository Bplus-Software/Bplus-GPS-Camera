package com.bplus.gpscamera;
import android.graphics.*;
import android.media.*;
import android.opengl.*;
import android.os.*;
import android.view.Surface;
import java.io.IOException;
import java.nio.*;
import java.util.concurrent.atomic.AtomicBoolean;

/* GL video pipeline: camera -> external texture -> EGL render -> TextureView display
   and (while recording) -> MediaCodec input surface -> MediaMuxer (mp4, with optional microphone audio).
   The stamp is drawn from a Bitmap (Stamp.draw) into an overlay texture refreshed
   about once per second. All GL work runs on one HandlerThread. */
final class VideoRecorder implements SurfaceTexture.OnFrameAvailableListener {
 interface OverlaySource{Bitmap frame(int w,int h,long time);}

 final android.hardware.Camera camera; final Surface display; final OverlaySource overlay;
 HandlerThread thread; Handler gl; android.opengl.EGLDisplay eglDisplay; android.opengl.EGLContext eglContext; android.opengl.EGLConfig eglConfig; android.opengl.EGLSurface displaySurface; SurfaceTexture cameraTexture; int externalTexture, overlayTexture; long lastOverlay; int surfaceW,surfaceH;
 MediaCodec encoder; android.opengl.EGLSurface encoderSurface; MediaMuxer muxer; int track=-1; boolean muxerStarted, recording; long startPts;
 final AtomicBoolean released=new AtomicBoolean(false); java.io.File previewFile; android.os.ParcelFileDescriptor output;
 long firstFrameNanos=-1; long recordedNanos; boolean frameAvailable;
 int oesProgram, quadProgram;

 VideoRecorder(android.hardware.Camera camera,Surface display,OverlaySource overlay){this.camera=camera;this.display=display;this.overlay=overlay;}

 void start(int width,int height)throws IOException{surfaceW=width;surfaceH=height;
  thread=new HandlerThread("video-gl");thread.start();gl=new Handler(thread.getLooper());
  runGl(this::initGl);
 }
 interface GlTask{void run()throws IOException;}
 void runGl(GlTask task)throws IOException{
  java.util.concurrent.FutureTask<Void> work=new java.util.concurrent.FutureTask<>(()->{task.run();return null;});
  if(gl==null||!gl.post(work))throw new IOException("Video worker stopped");
  try{work.get(4,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();work.cancel(false);throw new IOException(e);}catch(java.util.concurrent.ExecutionException|java.util.concurrent.TimeoutException e){work.cancel(false);throw new IOException(e);}
 }
 SurfaceTexture cameraSurfaceTexture(){return cameraTexture;}
 void startRecording(final ParcelFileDescriptor out,final int w,final int h,final boolean withAudio,final int orientationHint)throws IOException{
  runGl(()->startEncoder(out,w,h,withAudio,orientationHint));
 }
 static final String VERT="uniform mat4 uMatrix;attribute vec4 aPos;attribute vec4 aTex;varying vec2 vTex;void main(){gl_Position=aPos;vTex=(uMatrix*aTex).xy;}";
 static final String FRAG_OES="#extension GL_OES_EGL_image_external : require\nprecision mediump float;varying vec2 vTex;uniform samplerExternalOES uTex;void main(){gl_FragColor=texture2D(uTex,vTex);}";
 static final String FRAG_2D="precision mediump float;varying vec2 vTex;uniform sampler2D uTex;void main(){gl_FragColor=texture2D(uTex,vTex);}";
 static final float[] BITMAP_Y={1,0,0,0,0,-1,0,0,0,0,1,0,0,1,0,1};

 void initGl(){
  eglDisplay=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);int[] ver=new int[2];EGL14.eglInitialize(eglDisplay,ver,0,ver,1);
  int[] attrs={EGL14.EGL_RED_SIZE,8,EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,EGL14.EGL_ALPHA_SIZE,8,EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,0x3142,1,EGL14.EGL_NONE};
  EGLConfig[] configs=new EGLConfig[1];int[] n=new int[1];EGL14.eglChooseConfig(eglDisplay,attrs,0,configs,0,1,n,0);eglConfig=configs[0];
  eglContext=EGL14.eglCreateContext(eglDisplay,eglConfig,EGL14.EGL_NO_CONTEXT,new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE},0);
  displaySurface=EGL14.eglCreateWindowSurface(eglDisplay,eglConfig,display,new int[]{EGL14.EGL_NONE},0);
  if(!EGL14.eglMakeCurrent(eglDisplay,displaySurface,displaySurface,eglContext))throw new IllegalStateException("Video preview surface unavailable");
  oesProgram=program(VERT,FRAG_OES);quadProgram=program(VERT,FRAG_2D);
  externalTexture=texture(true);overlayTexture=texture(false);
  cameraTexture=new SurfaceTexture(externalTexture);cameraTexture.setOnFrameAvailableListener(this,gl);
 }

 static int program(String v,String f){int vs=shader(GLES20.GL_VERTEX_SHADER,v),fs=shader(GLES20.GL_FRAGMENT_SHADER,f);int p=GLES20.glCreateProgram();GLES20.glAttachShader(p,vs);GLES20.glAttachShader(p,fs);GLES20.glLinkProgram(p);return p;}
 static int shader(int type,String src){int s=GLES20.glCreateShader(type);GLES20.glShaderSource(s,src);GLES20.glCompileShader(s);return s;}
 static int texture(boolean external){int[] t=new int[1];GLES20.glGenTextures(1,t,0);int target=external?0x8D65:GLES20.GL_TEXTURE_2D;GLES20.glBindTexture(target,t[0]);GLES20.glTexParameteri(target,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);GLES20.glTexParameteri(target,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);GLES20.glTexParameteri(target,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);GLES20.glTexParameteri(target,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);return t[0];}

 static final float[] POS={-1,-1,1,-1,-1,1,1,1},TEX={0,0,1,0,0,1,1,1};
 void draw(int prog,int tex,int target,float[] matrix){
  GLES20.glUseProgram(prog);
  int tm=target==0?0x8D65:GLES20.GL_TEXTURE_2D;GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(tm,tex);
  GLES20.glUniform1i(GLES20.glGetUniformLocation(prog,"uTex"),0);GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog,"uMatrix"),1,false,matrix,0);
  FloatBuffer p=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();p.put(POS).position(0);
  FloatBuffer t=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();t.put(TEX).position(0);
  int ap=GLES20.glGetAttribLocation(prog,"aPos");GLES20.glEnableVertexAttribArray(ap);GLES20.glVertexAttribPointer(ap,2,GLES20.GL_FLOAT,false,0,p);
  int at=GLES20.glGetAttribLocation(prog,"aTex");GLES20.glEnableVertexAttribArray(at);GLES20.glVertexAttribPointer(at,2,GLES20.GL_FLOAT,false,0,t);
  if(target!=0){GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_ONE,GLES20.GL_ONE_MINUS_SRC_ALPHA);}
  GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);if(target!=0)GLES20.glDisable(GLES20.GL_BLEND);
  GLES20.glDisableVertexAttribArray(ap);GLES20.glDisableVertexAttribArray(at);
 }

 final float[] mtx=new float[16],motionCrop=new float[16],motionMtx=new float[16];
 boolean cropMotion;float sourceAspect;
 static float[] centeredCrop(float source,float dest){
  if(!Float.isFinite(source)||!Float.isFinite(dest)||source<=0||dest<=0)return new float[]{1,1};
  return new float[]{Math.min(1,dest/source),Math.min(1,source/dest)};
 }
 void keepMotionFraming(float aspect){sourceAspect=aspect;cropMotion=true;}
 float[] encoderTransform(){
  if(!cropMotion)return mtx;
  android.opengl.Matrix.multiplyMM(motionMtx,0,mtx,0,motionCrop,0);
  return motionMtx;
 }
 @Override public void onFrameAvailable(SurfaceTexture st){if(released.get())return;try{render();}catch(RuntimeException e){videoFailed=true;recording=false;}}

 void render(){
  if(eglDisplay==null)return;
  try{cameraTexture.updateTexImage();}catch(RuntimeException e){return;}
  cameraTexture.getTransformMatrix(mtx);
  long now=System.nanoTime();
  if(recording&&now-lastOverlay>900000000L){lastOverlay=now;Bitmap o=overlay.frame(surfaceW,surfaceH,System.currentTimeMillis());if(o!=null){GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,overlayTexture);GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,o,0);o.recycle();}}
  EGL14.eglMakeCurrent(eglDisplay,displaySurface,displaySurface,eglContext);
  GLES20.glViewport(0,0,surfaceW,surfaceH);draw(oesProgram,externalTexture,0,mtx);
  EGLExt.eglPresentationTimeANDROID(eglDisplay,displaySurface,now);EGL14.eglSwapBuffers(eglDisplay,displaySurface);
  if(recording&&encoderSurface!=null){
   if(firstFrameNanos<0)firstFrameNanos=cameraTexture.getTimestamp();
   EGL14.eglMakeCurrent(eglDisplay,encoderSurface,encoderSurface,eglContext);
   GLES20.glViewport(0,0,encW,encH);draw(oesProgram,externalTexture,0,encoderTransform());draw(quadProgram,overlayTexture,1,BITMAP_Y);
   EGLExt.eglPresentationTimeANDROID(eglDisplay,encoderSurface,cameraTexture.getTimestamp()-firstFrameNanos+1);EGL14.eglSwapBuffers(eglDisplay,encoderSurface);
   recordedNanos=cameraTexture.getTimestamp()-firstFrameNanos;drain(false);
  }
 }

 int encW,encH; MediaCodec audioEncoder; Thread audioThread; volatile boolean audioRunning,audioFailed; boolean videoFailed; volatile AudioRecord activeMic; int videoSamples,audioSamples; int tracksExpected=1,tracksAdded=0,audioTrack=-1; final Object muxLock=new Object();
 void startEncoder(ParcelFileDescriptor out,int w,int h,boolean withAudio,int orientationHint)throws IOException{
  encW=w;encH=h;
  if(cropMotion){float[] xy=centeredCrop(sourceAspect,(float)w/h);android.opengl.Matrix.setIdentityM(motionCrop,0);motionCrop[0]=xy[0];motionCrop[5]=xy[1];motionCrop[12]=(1-xy[0])/2;motionCrop[13]=(1-xy[1])/2;}
  MediaFormat f=MediaFormat.createVideoFormat("video/avc",w,h);
  f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
  f.setInteger(MediaFormat.KEY_BIT_RATE,Math.min(5000000,Math.max(2500000,w*h*2)));f.setInteger(MediaFormat.KEY_FRAME_RATE,30);f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
  encoder=MediaCodec.createEncoderByType("video/avc");encoder.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
  Surface input=encoder.createInputSurface();encoder.start();
  encoderSurface=EGL14.eglCreateWindowSurface(eglDisplay,eglConfig,input,new int[]{EGL14.EGL_NONE},0);
  muxer=new MediaMuxer(out.getFileDescriptor(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);if(orientationHint>=0)muxer.setOrientationHint(orientationHint);
  track=-1;muxerStarted=false;firstFrameNanos=-1;recordedNanos=0;lastOverlay=0;tracksExpected=withAudio?2:1;tracksAdded=0;videoSamples=audioSamples=0;audioTrack=-1;audioFailed=false;videoFailed=false;recording=true;output=out;
  if(withAudio)startAudio();
 }
 void startAudio()throws IOException{
  MediaFormat af=MediaFormat.createAudioFormat("audio/mp4a-latm",44100,1);
  af.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);af.setInteger(MediaFormat.KEY_BIT_RATE,128000);
  audioEncoder=MediaCodec.createEncoderByType("audio/mp4a-latm");audioEncoder.configure(af,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);audioEncoder.start();
  final int bufSize=Math.max(android.media.AudioRecord.getMinBufferSize(44100,android.media.AudioFormat.CHANNEL_IN_MONO,android.media.AudioFormat.ENCODING_PCM_16BIT),8192);
  final android.media.AudioRecord record=new android.media.AudioRecord(android.media.MediaRecorder.AudioSource.MIC,44100,android.media.AudioFormat.CHANNEL_IN_MONO,android.media.AudioFormat.ENCODING_PCM_16BIT,bufSize);
  try{if(record.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Microphone unavailable");record.startRecording();if(record.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("Microphone did not start");}catch(IOException|RuntimeException e){record.release();throw e;}
  activeMic=record;audioRunning=true;final MediaCodec codec=audioEncoder;
  audioThread=new Thread(()->{
   MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();byte[] chunk=new byte[bufSize];long samples=0;
   try{
    while(audioRunning){
     int slot=codec.dequeueInputBuffer(10000);
     if(slot>=0){ByteBuffer b=codec.getInputBuffer(slot);if(b==null)throw new IllegalStateException("AAC input missing");b.clear();int n=record.read(chunk,0,Math.min(chunk.length,b.remaining())&~1);
      if(n<0&&audioRunning)throw new IllegalStateException("Microphone read failed");if(n>0)b.put(chunk,0,n);codec.queueInputBuffer(slot,0,Math.max(n,0),samples*1000000L/44100,0);samples+=Math.max(n,0)/2;}
     drainAudio(info);
    }
    int slot=codec.dequeueInputBuffer(10000);if(slot>=0)codec.queueInputBuffer(slot,0,0,samples*1000000L/44100,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
    drainAudio(info);
   }catch(RuntimeException e){audioFailed=true;}
   finally{try{record.stop();}catch(RuntimeException ignored){}record.release();activeMic=null;}
  },"audio-enc");audioThread.start();
 }
 void drainAudio(MediaCodec.BufferInfo info){
  while(true){int i=audioEncoder.dequeueOutputBuffer(info,0);
   if(i==MediaCodec.INFO_TRY_AGAIN_LATER)break;
   if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){synchronized(muxLock){audioTrack=muxer.addTrack(audioEncoder.getOutputFormat());if(++tracksAdded==tracksExpected){muxer.start();muxerStarted=true;}}continue;}
   if(i<0)continue;
   ByteBuffer b=audioEncoder.getOutputBuffer(i);
   if(b!=null&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0)info.size=0;
   if(b!=null&&info.size>0)synchronized(muxLock){if(muxerStarted&&audioTrack>=0){b.position(info.offset);b.limit(info.offset+info.size);muxer.writeSampleData(audioTrack,b,info);audioSamples++;}}
   audioEncoder.releaseOutputBuffer(i,false);
   if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
  }
 }

 void endAudio(){audioRunning=false;AudioRecord mic=activeMic;if(mic!=null)try{mic.stop();}catch(RuntimeException ignored){}
  if(audioThread!=null){try{audioThread.join(1500);}catch(InterruptedException e){Thread.currentThread().interrupt();}if(audioThread.isAlive()){audioFailed=true;return;}audioThread=null;}
  if(audioEncoder!=null){try{audioEncoder.stop();}catch(RuntimeException ignored){}audioEncoder.release();audioEncoder=null;}
 }
 boolean stopRecording(){endAudio();final boolean[] ok={false};
  try{runGl(()->{recording=false;try{drain(true);synchronized(muxLock){if(!videoFailed&&muxerStarted&&videoSamples>0&&(tracksExpected==1||!audioFailed&&audioSamples>0)){muxer.stop();ok[0]=true;muxerStarted=false;}}}finally{clearEncoder();}});}catch(IOException e){return false;}
  return ok[0];
 }
 void clearEncoder(){synchronized(muxLock){if(muxer!=null){try{muxer.release();}catch(RuntimeException ignored){}muxer=null;}muxerStarted=false;}
  if(encoderSurface!=null){EGL14.eglMakeCurrent(eglDisplay,displaySurface,displaySurface,eglContext);EGL14.eglDestroySurface(eglDisplay,encoderSurface);encoderSurface=null;}
  if(encoder!=null){try{encoder.stop();}catch(RuntimeException ignored){}encoder.release();encoder=null;}
  try{if(output!=null)output.close();}catch(IOException ignored){}output=null;
 }
 void drain(boolean end){
  if(encoder==null)return;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
  if(end)encoder.signalEndOfInputStream();long deadline=System.nanoTime()+1500000000L;
  while(!end||System.nanoTime()<deadline){int i=encoder.dequeueOutputBuffer(info,end?10000:0);
   if(i==MediaCodec.INFO_TRY_AGAIN_LATER){if(!end)break;if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;continue;}
   if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){synchronized(muxLock){track=muxer.addTrack(encoder.getOutputFormat());if(++tracksAdded==tracksExpected){muxer.start();muxerStarted=true;}}continue;}
   if(i<0)continue;
   ByteBuffer b=encoder.getOutputBuffer(i);if(b==null)break;
   if((info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0)info.size=0;
   if(info.size>0)synchronized(muxLock){if(muxerStarted){b.position(info.offset);b.limit(info.offset+info.size);muxer.writeSampleData(track,b,info);videoSamples++;}}
   encoder.releaseOutputBuffer(i,false);
   if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
  }
 }

 void release(){if(!released.compareAndSet(false,true))return;endAudio();try{runGl(()->{recording=false;releaseGl();});}catch(IOException ignored){}finally{if(thread!=null)thread.quitSafely();display.release();}}

 void releaseGl(){
  clearEncoder();
  if(cameraTexture!=null){cameraTexture.release();cameraTexture=null;}
  if(displaySurface!=null){EGL14.eglDestroySurface(eglDisplay,displaySurface);displaySurface=null;}
  if(eglContext!=null){EGL14.eglDestroyContext(eglDisplay,eglContext);eglContext=null;}
  if(eglDisplay!=null){EGL14.eglTerminate(eglDisplay);eglDisplay=null;}
 }
}
