import com.chad.pianotranscriber.preview.PreviewScale;
import com.chad.pianotranscriber.songs.Note;
import java.util.*;
public class PreviewCheck {
    public static void main(String[] args){
        List<Note> notes=new ArrayList<>();
        for(int i=0;i<8;i++)notes.add(new Note(i%2==0?60:62,i*.048,i*.048+.048,false));
        double seconds=PreviewScale.autoSeconds(notes);
        double pixels=.048*PreviewScale.pixelsPerSecond(240,seconds);
        if(seconds>.5||pixels<24)throw new AssertionError("Fast notes too compressed: "+pixels);
        if(Math.abs(notes.get(7).start-.336)>1e-8)throw new AssertionError("Timing changed");
        if(PreviewScale.autoSeconds(Arrays.asList(new Note(60,0,1,false)))<1.5)throw new AssertionError("Slow view");
        System.out.println("PASS: automatic zoom, visible 48 ms notes, unchanged timestamps");
    }
}
