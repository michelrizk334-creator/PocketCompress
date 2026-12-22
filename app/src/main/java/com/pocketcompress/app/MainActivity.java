package com.pocketcompress.app;

import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.Executors;

@androidx.media3.common.util.UnstableApi
public class MainActivity extends Activity {
 static final String[] NAMES={"High quality","Balanced","Maximum compression","Custom size"};
 static final int BG=0xff0c1421, CARD=0xff172538, ACCENT=0xff55debc, FG=0xffedf5ff, MUTED=0xffa5b6ca;
 final Handler handler=new Handler(Looper.getMainLooper());
 final java.util.concurrent.ExecutorService io=Executors.newSingleThreadExecutor();
 final ArrayList<Clip> clips=new ArrayList<>();
 LinearLayout root, choices;
 TextView summary,status; Button pick,compress,cancel; Switch codec; EditText target; Spinner resolution;
 ProgressBar progress;
 int selected=1,index; boolean running=false, saving=false; long totalSaved;
 Transformer transformer; File temp;
 static class Clip { Uri uri; String name; long size,ms; int w,h; boolean audio; }
 @Override public void onCreate(Bundle b) {
  super.onCreate(b);
  getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
  ScrollView sc=new ScrollView(this); sc.setFillViewport(true); sc.setBackgroundColor(BG);
  root=new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(20),dp(26),dp(20),dp(28)); sc.addView(root);
  if(Build.VERSION.SDK_INT>=35) root.setOnApplyWindowInsetsListener((v,i)->{
   android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars());
   root.setPadding(dp(20)+a.left,dp(26)+a.top,dp(20)+a.right,dp(28)+a.bottom); return i;
  });
  setContentView(sc);
  text(root,"PocketCompress",30,FG,true);
  text(root,"Offline video compression • No uploads",14,ACCENT,false);
  pick=button(root,"Choose videos",()->openPicker());
  summary=text(root,"Select videos to see estimated output sizes.",15,MUTED,false);
  codec=new Switch(this); codec.setText("H.265 / HEVC (smaller files)"); codec.setTextColor(FG); codec.setChecked(false); root.addView(codec);
  codec.setOnCheckedChangeListener((v,checked)->refresh());
  text(root,"Compression options",19,FG,true);
  choices=new LinearLayout(this); choices.setOrientation(1); root.addView(choices);
  target=new EditText(this); target.setInputType(8194); target.setHint("Target MB per video"); target.setText("25"); target.setTextColor(FG); root.addView(target);
  resolution=new Spinner(this); resolution.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"1080p","720p","480p"})); resolution.setSelection(1); root.addView(resolution);
  target.addTextChangedListener(new android.text.TextWatcher(){ public void beforeTextChanged(CharSequence s,int a,int c,int f){} public void onTextChanged(CharSequence s,int a,int b,int c){refresh();} public void afterTextChanged(android.text.Editable e){} });
  resolution.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){ public void onItemSelected(AdapterView<?> p,View v,int pos,long id){refresh();} public void onNothingSelected(AdapterView<?> p){} });
  compress=button(root,"Compress and save",()->start());
  cancel=button(root,"Cancel",()->cancelExport()); cancel.setVisibility(View.GONE);
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); progress.setMax(100); root.addView(progress);
  status=text(root,"Original files are never modified.",14,MUTED,false);
  refresh();
 }
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView text(LinearLayout parent,String t,int sp,int color,boolean bold){TextView v=new TextView(this);v.setText(t);v.setTextSize(sp);v.setTextColor(color);if(bold)v.setTypeface(null,Typeface.BOLD);v.setPadding(0,dp(8),0,dp(8));parent.addView(v);return v;}
 Button button(LinearLayout parent,String t,Runnable callback){Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setOnClickListener(v->callback.run());parent.addView(b);return b;}
 String fmt(long b){return String.format(Locale.US,"%.1f MB",b/1000000.0);}
 double custom(){try{return Double.parseDouble(target.getText().toString());}catch(Exception e){return 0;}}
 int audio(Clip c,int p){return c.audio?Estimate.AUDIO[Math.min(p,2)]:0;}
 int bitrate(Clip c,int p){return p==3?Estimate.customBitrate(c.ms,custom(),audio(c,p)):Estimate.bitrate(p,c.size,c.ms,codec.isChecked(),c.audio);}
 long estimate(Clip c,int p){return Estimate.bytes(c.ms,bitrate(c,p),audio(c,p));}
 long original(){long n=0;for(Clip c:clips)n+=c.size;return n;}
 long projected(int p){long n=0;for(Clip c:clips)n+=estimate(c,p);return n;}
 void refresh(){
  if(choices==null||target==null||running)return;
  choices.removeAllViews();
  summary.setText(clips.isEmpty()?"Select videos to see estimated output sizes.":clips.size()+" video"+(clips.size()==1?"":"s")+"  •  Original "+fmt(original()));
  for(int p=0;p<4;p++){
   final int k=p;
   LinearLayout tile=new LinearLayout(this);tile.setOrientation(1);tile.setPadding(dp(15),dp(8),dp(15),dp(8));
   GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(14));bg.setColor(CARD);bg.setStroke(dp(p==selected?2:1),p==selected?ACCENT:0xff31445c);tile.setBackground(bg);
   LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,-2);l.bottomMargin=dp(9);choices.addView(tile,l);
   text(tile,(p==selected?"●  ":"○  ")+NAMES[p],17,FG,true);
   String detail=p==3?"Choose a target size per video":Estimate.SHORT_SIDE[p]+"p max • "+(p==0?"Retain detail":p==1?"Quality / size balance":"Smallest preset");
   if(!clips.isEmpty()&&(p!=3||custom()>0)){
    long out=projected(p);int pct=Estimate.savings(original(),out);
    detail+="\nEstimated "+fmt(out)+"  •  "+(pct>=0?pct+"% smaller":(-pct)+"% larger");
    if(p==3&&out>custom()*1000000*clips.size()*1.03)detail+="\nTarget below minimum bitrate";
   }
   text(tile,detail,14,MUTED,false);tile.setOnClickListener(v->{selected=k;refresh();});
  }
  target.setVisibility(selected==3?View.VISIBLE:View.GONE);resolution.setVisibility(selected==3?View.VISIBLE:View.GONE);
  if(compress!=null)compress.setEnabled(!clips.isEmpty()&&(selected!=3||custom()>0));
 }
 void openPicker(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(i,77);}
 @Override protected void onActivityResult(int r,int c,Intent data){
  super.onActivityResult(r,c,data);if(r!=77||c!=RESULT_OK||data==null)return;
  ArrayList<Uri> uris=new ArrayList<>();if(data.getClipData()!=null){for(int j=0;j<data.getClipData().getItemCount();j++)uris.add(data.getClipData().getItemAt(j).getUri());}else if(data.getData()!=null)uris.add(data.getData());
  clips.clear();pick.setEnabled(false);refresh();status.setText("Reading video details…");
  io.execute(()->{ArrayList<Clip> list=new ArrayList<>();for(Uri u:uris){try{list.add(read(u));}catch(Exception ignored){}}
   runOnUiThread(()->{clips.addAll(list);pick.setEnabled(true);status.setText(list.size()==uris.size()?"Estimates use duration and requested bitrates; actual results vary.":"Some videos could not be read. Only readable videos are selected.");refresh();});
  });
 }
 Clip read(Uri u)throws Exception{
  Clip c=new Clip();c.uri=u;c.name="video";
  try(Cursor q=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){if(q!=null&&q.moveToFirst()){c.name=q.getString(0);c.size=q.getLong(1);}}
  MediaMetadataRetriever m=new MediaMetadataRetriever();try{m.setDataSource(this,u);c.ms=Long.parseLong(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));c.w=Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));c.h=Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));int rot=Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));if(rot==90||rot==270){int t=c.w;c.w=c.h;c.h=t;}c.audio="yes".equals(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));}finally{m.release();}
  if(c.ms<=0||c.size<=0||c.w<=0||c.h<=0)throw new IOException("Unknown video metadata");return c;
 }
 void lock(boolean b){running=b;pick.setEnabled(!b);codec.setEnabled(!b);target.setEnabled(!b);resolution.setEnabled(!b);compress.setEnabled(!b);for(int i=0;i<choices.getChildCount();i++)choices.getChildAt(i).setEnabled(!b);cancel.setVisibility(b?View.VISIBLE:View.GONE);getWindow().setFlags(b?WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON:0,WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
 void start(){if(clips.isEmpty())return;if(selected==3&&custom()<=0)return;index=0;totalSaved=0;lock(true);next();}
 void next(){
  if(!running)return;
  if(index==clips.size()){lock(false);progress.setProgress(100);status.setText("Saved "+clips.size()+" compressed video(s) in Movies/PocketCompress.\n"+fmt(original())+" → "+fmt(totalSaved)+" • "+Estimate.savings(original(),totalSaved)+"% reduction");refresh();return;}
  Clip c=clips.get(index);int p=selected;int side=Estimate.SHORT_SIDE[p==3?resolution.getSelectedItemPosition():p];int height=(int)Math.min(c.h, c.w<c.h?side*(double)c.h/c.w:side);height=Math.max(2,height/2*2);
  // Request a small resize when already at the chosen height to force a video encode.
  if(height==c.h&&height>4)height-=2;
  try{
   temp=File.createTempFile("compress-",".mp4",getCacheDir());if(!temp.delete())throw new IOException("Cannot prepare output");
   DefaultEncoderFactory f=new DefaultEncoderFactory.Builder(this)
      .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder().setBitrate(bitrate(c,p)).build())
      .setRequestedAudioEncoderSettings(new AudioEncoderSettings.Builder().setBitrate(Estimate.AUDIO[Math.min(p,2)]).build()).build();
   EditedMediaItem item=new EditedMediaItem.Builder(MediaItem.fromUri(c.uri))
      .setEffects(new Effects(Collections.emptyList(),Collections.singletonList(Presentation.createForHeight(height)))).build();
   transformer=new Transformer.Builder(this).setEncoderFactory(f).setVideoMimeType(codec.isChecked()?MimeTypes.VIDEO_H265:MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
    .addListener(new Transformer.Listener(){
     @Override public void onCompleted(Composition composition,ExportResult result){if(running)save(c);}
     @Override public void onError(Composition composition,ExportResult result,ExportException e){fail(e.getMessage());}
    }).build();
   status.setText("Compressing "+(index+1)+"/"+clips.size()+" • "+c.name);transformer.start(item,temp.getAbsolutePath());handler.post(tick);
  }catch(Exception e){fail(e.getMessage());}
 }
 final Runnable tick=new Runnable(){public void run(){if(!running||saving||transformer==null)return;ProgressHolder h=new ProgressHolder();if(transformer.getProgress(h)==Transformer.PROGRESS_STATE_AVAILABLE)progress.setProgress((index*100+h.progress)/clips.size());handler.postDelayed(this,300);}};
 void save(Clip c){
  handler.removeCallbacks(tick);saving=true;cancel.setEnabled(false);status.setText("Saving to gallery…");File file=temp;
  io.execute(()->{Uri u=null;try{long len=file.length();if(len<=0)throw new IOException("Empty export");
   ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.DISPLAY_NAME,c.name.replaceFirst("\\.[^.]+$","")+"_compressed_"+System.currentTimeMillis()+".mp4");v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");v.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/PocketCompress");v.put(MediaStore.Video.Media.IS_PENDING,1);
   u=getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Cannot create gallery item");
   try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(u)){if(out==null)throw new IOException("Cannot write gallery item");byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
   ContentValues done=new ContentValues();done.put(MediaStore.Video.Media.IS_PENDING,0);getContentResolver().update(u,done,null,null);file.delete();
   runOnUiThread(()->{saving=false;cancel.setEnabled(true);totalSaved+=len;index++;next();});
  }catch(Exception e){if(u!=null)getContentResolver().delete(u,null,null);runOnUiThread(()->{saving=false;cancel.setEnabled(true);fail(e.getMessage());});}});
 }
 void cancelExport(){if(saving)return;handler.removeCallbacks(tick);if(transformer!=null)transformer.cancel();if(temp!=null)temp.delete();lock(false);status.setText("Cancelled. Previously saved videos remain in your gallery.");refresh();}
 void fail(String m){handler.removeCallbacks(tick);if(temp!=null)temp.delete();lock(false);status.setText("Compression stopped: "+m+"\nPrevious outputs remain saved.");refresh();}
 @Override protected void onDestroy(){handler.removeCallbacks(tick);if(running&&!saving&&transformer!=null){transformer.cancel();if(temp!=null)temp.delete();}io.shutdown();super.onDestroy();}
}
