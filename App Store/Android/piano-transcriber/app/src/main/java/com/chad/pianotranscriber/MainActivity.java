package com.chad.pianotranscriber;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.AudioAttributes;
import android.media.AudioManager;
import com.chad.pianotranscriber.audio.WavProcessing;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.chad.pianotranscriber.audio.AudioCapture;
import com.chad.pianotranscriber.recognition.BasicPitch;
import com.chad.pianotranscriber.songs.*;
import com.chad.pianotranscriber.preview.FallingNotes;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class MainActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final AudioCapture capture=new AudioCapture();
    private TextView status,clock,micInfo;
    private ProgressBar micLevel;
    private Button record,stop,analyze,play,export,saveAudio;
    private SeekBar seek;
    private Spinner difficulty,micMode,recognitionMode,zoomMode,speedMode;
    private LinearLayout setupPanel;
    private Button expandPreview;
    private boolean expanded;
    private float playbackSpeed=1f;
    private FallingNotes preview;
    private File wav,rawWav,analysisWav,exportWav;
    private MediaPlayer player;
    private List<Note> original=Collections.emptyList(),visible=Collections.emptyList();
    private boolean busy,seeking,closed,finalizing;
    private long started;
    private String exportText;
    private final Runnable refresh=new Runnable(){
        public void run(){
            if(closed)return;
            if(capture.running()){
                clock.setText(format((SystemClock.elapsedRealtime()-started)/1000.0));
                double db=capture.levelDb();
                micLevel.setProgress((int)Math.max(0,Math.min(100,(db+60)*100/60)));
                micInfo.setText(String.format(Locale.US,"%s • %.0f dBFS%s",capture.sourceName(),db,db<-45?" • quiet":""));
            }
            else if(player!=null&&!seeking){
                try{int position=player.getCurrentPosition();preview.time(position/1000.0);seek.setProgress(position);clock.setText(format(position/1000.0)+" / "+format(player.getDuration()/1000.0));}catch(IllegalStateException ignored){}
            }
            handler.postDelayed(this,30);
        }
    };

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff111722);
        root.setPadding(dp(14),dp(12),dp(14),dp(12));root.setFitsSystemWindows(true);
        root.addView(text("Piano Transcriber",24));
        status=text("Record audio from any nearby source.",14);root.addView(status);
        clock=text("0:00",16);root.addView(clock);
        setupPanel=new LinearLayout(this);setupPanel.setOrientation(1);root.addView(setupPanel);
        micMode=new Spinner(this);
        micMode.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Standard mic (automatic gain)","Raw music mic", "Camcorder mic"}));
        setupPanel.addView(micMode);
        micInfo=text("Microphone level",12);setupPanel.addView(micInfo);
        micLevel=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);micLevel.setMax(100);setupPanel.addView(micLevel,new LinearLayout.LayoutParams(-1,dp(8)));
        LinearLayout actions=row(setupPanel);
        record=button(actions,"Record",v->requestRecording());
        stop=button(actions,"Stop",v->{capture.stop();status.setText("Finishing recording…");controls();});
        analyze=button(actions,"Analyze",v->analyze());
        difficulty=new Spinner(this);
        difficulty.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Original • full range","Easy • C2 and C3","Easy • white keys only"}));
        setupPanel.addView(difficulty);
        recognitionMode=new Spinner(this);
        recognitionMode.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Attack focus (less false notes)","Broad detection (soft or sustained notes)"}));
        setupPanel.addView(recognitionMode);
        preview=new FallingNotes(this);root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout viewControls=row(root);
        zoomMode=new Spinner(this);
        zoomMode.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Auto zoom","Close · 0.35s","Detail · 0.6s","Normal · 1.2s","Wide · 3s"}));
        viewControls.addView(zoomMode,new LinearLayout.LayoutParams(0,dp(44),1));
        zoomMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> p){}
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){preview.zoom(new double[]{0,.35,.6,1.2,3}[i]);}
        });
        speedMode=new Spinner(this);
        speedMode.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"1× speed","0.75× speed","0.5× speed"}));
        viewControls.addView(speedMode,new LinearLayout.LayoutParams(0,dp(44),1));
        speedMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> p){}
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){playbackSpeed=new float[]{1f,.75f,.5f}[i];if(player!=null&&player.isPlaying())applyPlaybackSpeed();}
        });
        expandPreview=button(viewControls,"Expand",v->{
            expanded=!expanded;
            setupPanel.setVisibility(expanded?View.GONE:View.VISIBLE);
            expandPreview.setText(expanded?"Controls":"Expand");
        });
        seek=new SeekBar(this);root.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){seeking=true;}
            public void onStopTrackingTouch(SeekBar b){seeking=false;if(player!=null)player.seekTo(b.getProgress());}
            public void onProgressChanged(SeekBar b,int p,boolean user){if(user)preview.time(p/1000.0);}
        });
        LinearLayout playback=row(root);
        play=button(playback,"Play audio",v->togglePlayback());
        export=button(playback,"Save TXT",v->export());
        saveAudio=button(playback,"Save WAV",v->saveWav());
        root.addView(text("Blue: lower register • Gold: upper register\nFalling notes follow the original recording.",12));
        difficulty.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> p){}
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){updateNotes();}
        });
        setContentView(root);controls();handler.post(refresh);
    }

    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}

    private TextView text(String value,int size){
        TextView t=new TextView(this);t.setText(value);t.setTextColor(0xffeeeeee);t.setTextSize(size);t.setPadding(0,dp(3),0,dp(3));return t;
    }

    private LinearLayout row(LinearLayout root){LinearLayout r=new LinearLayout(this);r.setOrientation(0);root.addView(r);return r;}

    private Button button(LinearLayout r,String label,View.OnClickListener listener){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setOnClickListener(listener);r.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));return b;
    }

    private String format(double seconds){int s=(int)Math.max(0,seconds);return String.format(Locale.US,"%d:%02d",s/60,s%60);}

    private void controls(){
        boolean recording=capture.running(),blocked=busy||finalizing||recording;
        record.setEnabled(!blocked);stop.setEnabled(recording);analyze.setEnabled(!blocked&&analysisWav!=null);micMode.setEnabled(!blocked);recognitionMode.setEnabled(!blocked);
        expandPreview.setEnabled(!blocked);speedMode.setEnabled(!blocked&&player!=null);play.setEnabled(!blocked&&player!=null);export.setEnabled(!blocked&&!visible.isEmpty());
        saveAudio.setEnabled(!blocked&&wav!=null);difficulty.setEnabled(!blocked);seek.setEnabled(player!=null&&!blocked);
    }

    private void requestRecording(){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);return;}
        startRecording();
    }

    @Override public void onRequestPermissionsResult(int r,String[] permissions,int[] results){
        super.onRequestPermissionsResult(r,permissions,results);
        if(r==1&&results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startRecording();
        else status.setText("Microphone permission is required.");
    }

    private void startRecording(){
        if(busy||finalizing||capture.finishing())return;
        releasePlayer();original=Collections.emptyList();visible=Collections.emptyList();preview.setNotes(visible);preview.time(0);
        File dir=new File(getFilesDir(),"Recordings");dir.mkdirs();wav=null;rawWav=null;analysisWav=null;
        File target=new File(dir,"recording-"+System.currentTimeMillis()+".wav");
        started=SystemClock.elapsedRealtime();finalizing=true;status.setText("Recording… play the music, then tap Stop.");
        capture.start(target,micMode.getSelectedItemPosition(),(file,error)->{
            if(error!=null){runOnUiThread(()->{if(closed)return;finalizing=false;status.setText(error.getMessage());controls();});return;}
            File listen=new File(dir,target.getName().replace(".wav","-listen.wav"));
            File model=new File(getCacheDir(),target.getName().replace(".wav","-model.wav"));
            try{
                WavProcessing.Result levels=WavProcessing.prepare(file,listen,model);
                runOnUiThread(()->{
                    if(closed)return;
                    finalizing=false;rawWav=file;wav=listen;analysisWav=model;
                    try{preparePlayer();}catch(Exception e){releasePlayer();status.setText("Playback error: "+e.getMessage());controls();return;}
                    micInfo.setText(String.format(Locale.US,"Captured %.0f dBFS • playback boost %+.1f dB",levels.inputDb,levels.gainDb));
                    status.setText("Recording ready. Play audio to check quality, or tap Analyze.");
                    controls();
                });
            }catch(Exception e){runOnUiThread(()->{
                if(closed)return;finalizing=false;rawWav=file;wav=file;analysisWav=null;
                try{preparePlayer();}catch(Exception ignored){releasePlayer();}
                status.setText("Original retained. Audio processing failed: "+e.getMessage());controls();
            });}
        });

        controls();
    }

    private void preparePlayer()throws IOException{
        releasePlayer();player=new MediaPlayer();player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());player.setDataSource(wav.getAbsolutePath());player.prepare();
        seek.setMax(player.getDuration());seek.setProgress(0);
        player.setOnCompletionListener(p->{play.setText("Play audio");preview.time(p.getDuration()/1000.0);});
    }

    private void analyze(){
        if(analysisWav==null||busy||finalizing||capture.running())return;
        if(player!=null&&player.isPlaying()){player.pause();play.setText("Play audio");}
        busy=true;status.setText("Analyzing locally… 0%");controls();File file=analysisWav;boolean focused=recognitionMode.getSelectedItemPosition()==0;
        new Thread(()->{
            try{
                List<Note> result=BasicPitch.transcribe(this,file,focused,p->runOnUiThread(()->{if(!closed)status.setText("Analyzing locally… "+p+"%");}));
                runOnUiThread(()->{
                    if(closed)return;original=result;busy=false;updateNotes();
                    status.setText(result.isEmpty()?"No confident notes found. Try a clearer recording.":result.size()+" detected notes. Play to compare with the audio.");
                    controls();
                });
            }catch(Exception e){runOnUiThread(()->{if(closed)return;busy=false;status.setText("Analysis failed: "+e.getMessage());controls();});}
        },"Local transcription").start();
    }

    private void updateNotes(){
        visible=SongConverter.convert(original,difficulty.getSelectedItemPosition());preview.setNotes(visible);
        if(!original.isEmpty()&&!busy)status.setText(visible.size()+" notes • "+difficulty.getSelectedItem());controls();
    }

    private void togglePlayback(){
        if(player==null)return;
        if(player.isPlaying()){player.pause();play.setText("Play audio");}
        else{if(player.getCurrentPosition()>=player.getDuration()-100)player.seekTo(0);player.start();applyPlaybackSpeed();play.setText("Pause");}
    }

    private void applyPlaybackSpeed(){
        try{player.setPlaybackParams(player.getPlaybackParams().setSpeed(playbackSpeed).setPitch(1f));}
        catch(RuntimeException e){status.setText("Playback speed unavailable on this device.");}
    }

    private void export(){
        if(visible.isEmpty())return;
        try{exportText=SongConverter.txt(visible,"Recorded song",120);}catch(IllegalArgumentException e){status.setText(e.getMessage());return;}
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("text/plain");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"Recorded_Song.txt");startActivityForResult(i,2);
    }

    private void saveWav(){
        if(wav==null)return;
        new android.app.AlertDialog.Builder(this).setTitle("Save recording").setItems(new String[]{"Volume-adjusted WAV","Original capture WAV"},(dialog,which)->{
            exportWav=which==0?wav:rawWav;
            if(exportWav==null)return;
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("audio/wav");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,which==0?"Recording_Adjusted.wav":"Original_Recording.wav");startActivityForResult(i,3);
        }).show();
    }

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||(request!=2&&request!=3))return;
        try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
            if(out==null)throw new IOException("No output stream");
            if(request==2)out.write(exportText.getBytes(StandardCharsets.UTF_8));
            else try(InputStream in=new FileInputStream(exportWav)){byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
            status.setText(request==2?"Song TXT saved.":"WAV saved.");
        }catch(Exception e){status.setText("Save failed: "+e.getMessage());}
    }

    private void releasePlayer(){if(player!=null){player.release();player=null;}if(play!=null)play.setText("Play audio");}

    @Override protected void onPause(){super.onPause();if(capture.running())capture.stop();if(player!=null&&player.isPlaying()){player.pause();play.setText("Play audio");}}

    @Override protected void onDestroy(){closed=true;capture.stop();releasePlayer();handler.removeCallbacks(refresh);super.onDestroy();}
}
