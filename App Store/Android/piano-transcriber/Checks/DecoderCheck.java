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
        System.out.println("PASS: overlap, octave mapping, white keys, TXT export");
    }
}
