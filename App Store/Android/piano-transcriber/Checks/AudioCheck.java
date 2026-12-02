import com.chad.pianotranscriber.audio.WavProcessing;
import java.io.*;
public class AudioCheck {
    public static void main(String[] args)throws Exception {
        File raw=File.createTempFile("raw",".wav"),play=File.createTempFile("play",".wav"),model=File.createTempFile("model",".wav");
        try{
            try(RandomAccessFile f=new RandomAccessFile(raw,"rw")){
                f.write(new byte[44]);for(int i=0;i<48000;i++)f.writeShort(Short.reverseBytes((short)(350*Math.sin(i*2*Math.PI*440/48000))));WavProcessing.header(f,48000,96000);
            }
            WavProcessing.Result result=WavProcessing.prepare(raw,play,model);
            if(result.gainDb<20||model.length()!=44144||play.length()!=96044)throw new AssertionError("Gain or duration");
            try(RandomAccessFile f=new RandomAccessFile(play,"r")){
                f.seek(44);int max=0;while(f.getFilePointer()<f.length())max=Math.max(max,Math.abs((int)Short.reverseBytes(f.readShort())));
                if(max<5000||max>29490)throw new AssertionError("Unexpected peak "+max);
            }
            System.out.println("PASS: quiet PCM amplification, no clipping, 48 kHz playback, 22.05 kHz model duration");
        }finally{raw.delete();play.delete();model.delete();}
    }
}
