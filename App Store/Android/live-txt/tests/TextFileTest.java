package com.sett.livetxt;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

public final class TextFileTest {
    private static String read(Path p) throws IOException {
        try (InputStream in=Files.newInputStream(p)) { return TextFile.read(in); }
    }
    public static void main(String[] args) throws Exception {
        String wall="│"+" ".repeat(52)+"│";
        for (int width : new int[]{45,52}) {
            for(String edges:new String[]{"┌┐","├┤","└┘"}){
                String border=edges.charAt(0)+"─".repeat(width)+edges.charAt(1);
                String grid=wall+"\n"+border+"\n"+wall;
                assert TextFile.borderColumns(grid,55,55+border.length())==54;
                assert TextFile.borderColumns(border,0,border.length())==width+2;
            }
        }
        assert TextFile.borderColumns("┌───┐\nHello!",0,5)==5;
        System.out.println("PASS: fixed-grid regular, short, standalone and unrelated rules");
        TextFile.Samples s = new TextFile.Samples(null);
        Path dir=Files.createTempDirectory("live-txt");
        Path f=dir.resolve("test file.txt"), replacement=dir.resolve("replaced");
        try {
            Files.createFile(f);
            assert s.offer(read(f));
            assert !s.offer(read(f));
            Files.write(f,"\uFEFFone\r\ntwo".getBytes(StandardCharsets.UTF_8));
            assert !s.offer(read(f)) && s.confirming();
            assert s.offer(read(f)) && s.shown.equals("one\ntwo");
            Files.write(f,"one\nnew".getBytes(StandardCharsets.UTF_8));
            assert !s.offer(read(f)) && s.offer(read(f));
            assert s.shown.equals("one\nnew");
            Files.write(f,new byte[0]);
            assert !s.offer(read(f));
            Files.write(f,"one\nnew".getBytes(StandardCharsets.UTF_8));
            assert !s.offer(read(f)) && !s.confirming();
            Files.write(f,"\nthird".getBytes(StandardCharsets.UTF_8),StandardOpenOption.APPEND);
            assert !s.offer(read(f)) && s.offer(read(f));
            assert s.shown.endsWith("third");
            Files.write(replacement,"Édit → 🌍\rLast".getBytes(StandardCharsets.UTF_16));
            Files.move(replacement,f,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            assert !s.offer(read(f)) && s.offer(read(f));
            assert s.shown.equals("Édit → 🌍\nLast");
            Files.delete(f);
            try { read(f); throw new AssertionError(); } catch(NoSuchFileException expected){}
            assert s.shown.contains("Last");
            Files.createFile(f);
            assert !s.offer(read(f)) && s.offer(read(f)) && s.shown.isEmpty();
            TextFile.Edit insert=new TextFile.Edit("abc\ndef","abc\nx\ndef");
            assert insert.move(5)==7;
            assert insert.move(2)==2;
            TextFile.Edit remove=new TextFile.Edit("abc\nx\ndef","abc\ndef");
            assert remove.move(7)==5;
            assert remove.target("abc\ndef")==4;
            String fresh="a\nHi\n\n\n";
            assert new TextFile.Edit("a\n\n\n",fresh).target(fresh)==3;
            try { TextFile.read(new ByteArrayInputStream(new byte[TextFile.LIMIT+1]));
                  throw new AssertionError(); } catch(TextFile.TooLarge expected) {}
            try { TextFile.read(new ByteArrayInputStream(new byte[]{0,1,2}));
                  throw new AssertionError(); } catch(TextFile.NotText expected) {}
            System.out.println("PASS: blank, rewrites, truncation, append, replacement, UTF, recovery, anchors, limits");
        } finally {
            Files.deleteIfExists(f); Files.deleteIfExists(replacement); Files.deleteIfExists(dir);
        }
    }
}
