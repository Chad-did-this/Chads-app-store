package com.sett.homeorganizerlab;
import java.util.*;
/** RFC-style CSV decoding, including commas, newlines, and escaped quotes. */
final class CsvRows {
 static List<List<String>> parse(String input){
  List<List<String>> out=new ArrayList<>();List<String> row=new ArrayList<>();StringBuilder cell=new StringBuilder();boolean quoted=false,closed=false;
  int start=input.startsWith("\uFEFF")?1:0;
  for(int i=start;i<input.length();i++){
   char c=input.charAt(i);
   if(quoted){if(c=='"'){if(i+1<input.length()&&input.charAt(i+1)=='"'){cell.append('"');i++;}else{quoted=false;closed=true;}}else cell.append(c);continue;}
   if(c=='"'){if(closed||cell.length()>0)throw new IllegalArgumentException("Invalid CSV quote.");quoted=true;continue;}
   if(c==','||c=='\r'||c=='\n'){row.add(cell.toString());cell.setLength(0);closed=false;
    if(c!=','){if(c=='\r'&&i+1<input.length()&&input.charAt(i+1)=='\n')i++;out.add(row);row=new ArrayList<>();}
    continue;}
   if(closed)throw new IllegalArgumentException("Unexpected character after CSV quote.");cell.append(c);
  }
  if(quoted)throw new IllegalArgumentException("Unclosed CSV quote.");
  if(closed||cell.length()>0||!row.isEmpty()){row.add(cell.toString());out.add(row);}
  return out;
 }
 static int cellIndex(String coordinate,int rows,int cols){
  if(!coordinate.matches("[A-J][1-8]"))throw new IllegalArgumentException("Invalid location: "+coordinate);
  int row=coordinate.charAt(0)-'A',col=coordinate.charAt(1)-'1';
  if(row>=rows||col>=cols)throw new IllegalArgumentException("Location outside current grid: "+coordinate);
  return row*cols+col;
 }
}
