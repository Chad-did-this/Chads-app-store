import com.chad.pianotranscriber.recognition.NoteDecoder;
import com.chad.pianotranscriber.songs.*;
import java.util.*;
public class DecoderCheck {
    public static void main(String[] args){
        NoteDecoder d=new NoteDecoder();
        for(int i=0;i<100;i++){
            float[] f=new float[88],o=new float[88];
            if(i>=10&&i<60)f[39]=.9f;
            if(i>=20&&i<70)f[43]=.9f;
            if(i==10)o[39]=.9f;
            if(i==20)o[43]=.9f;
            d.frame(i*.012,f,o);
        }
        List<Note> n=d.complete(1.2);
        if(n.size()!=2||n.get(0).midi!=60||n.get(1).midi!=64||n.get(0).end<n.get(1).start)throw new AssertionError("Chord tracking failed");
        List<Note> white=SongConverter.convert(Arrays.asList(new Note(37,0,.2,true),new Note(73,.3,.5,false)),2);
        if(white.get(0).midi!=48||white.get(1).midi!=60)throw new AssertionError("White key conversion failed");
        String txt=SongConverter.txt(white,"Test",120);
        if(!txt.contains("[Both Hands]")||txt.contains("C#"))throw new AssertionError("Export failed");
        rapidAlternating();
        repeatedHeldPitch();
        rejectNoise();
        System.out.println("PASS: overlap, octave mapping, white keys, TXT export, rapid alternation, repeated attacks, weak noise rejection");
    }
    private static void rapidAlternating(){
        NoteDecoder d=new NoteDecoder(true);
        for(int i=0;i<40;i++){
            float[] f=new float[88],o=new float[88];
            if(i<32){int key=(i/4)%2==0?39:41;f[key]=.85f;if(i%4==0)o[key]=.90f;}
            d.frame(i*.012,f,o);
        }
        List<Note> notes=d.complete(.48);
        if(notes.size()!=8)throw new AssertionError("Rapid C/D count "+notes.size());
        for(int i=0;i<8;i++)if(notes.get(i).midi!=(i%2==0?60:62)||notes.get(i).end-notes.get(i).start>.065)throw new AssertionError("Rapid C/D sequence");
    }

    private static void repeatedHeldPitch(){
        NoteDecoder d=new NoteDecoder(true);
        for(int i=0;i<28;i++){
            float[] f=new float[88],o=new float[88];
            if(i<24){f[39]=.78f;if(i%4==0)o[39]=.90f;}
            d.frame(i*.012,f,o);
        }
        if(d.complete(.336).size()!=6)throw new AssertionError("Repeated strike on ringing key");
    }

    private static void rejectNoise(){
        NoteDecoder d=new NoteDecoder(true);
        for(int i=0;i<30;i++){
            float[] f=new float[88],o=new float[88];
            f[25]=.46f;f[50]=i%3==0?.28f:.08f;
            if(i==9){o[50]=.9f;f[50]=.8f;}
            d.frame(i*.012,f,o);
        }
        if(!d.complete(.36).isEmpty())throw new AssertionError("Weak steady noise or one-frame transient accepted");
    }
}
