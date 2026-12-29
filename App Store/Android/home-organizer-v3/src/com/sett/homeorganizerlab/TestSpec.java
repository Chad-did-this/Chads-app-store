package com.sett.homeorganizerlab;
final class TestSpec {
 static final String[] NAMES={"Inspect visible screen","Scan all home pages","Swipe left to next page","Swipe right to previous page","Open app drawer","Open folder","Move app on home","Move widget on home","Extract from open folder","Extract from open drawer","Remove one shortcut (not uninstall)","Verify cell occupancy (no move)"};
 static final int INSPECT=0,SCAN=1,NEXT=2,PREV=3,DRAWER=4,FOLDER=5,APP=6,WIDGET=7,EXTRACT_FOLDER=8,EXTRACT_DRAWER=9,REMOVE=10,EMPTY=11;
 final int kind,cols,rows,sourceRow,sourceCol,targetRow,targetCol,delta,hold,lift,edge,settle;final String label;
 TestSpec(int kind,int cols,int rows,int sr,int sc,int tr,int tc,int delta,int hold,int lift,int edge,int settle,String label){
  if(kind<0||kind>=NAMES.length||cols<2||cols>8||rows<2||rows>10||sr<1||sr>rows||sc<1||sc>cols||tr<1||tr>rows||tc<1||tc>cols||Math.abs(delta)>19||hold<350||hold>2200||lift<150||lift>1500||edge<350||edge>2500||settle<100||settle>1500)throw new IllegalArgumentException("Check grid, cells, page offset and timing.");
  this.kind=kind;this.cols=cols;this.rows=rows;sourceRow=sr;sourceCol=sc;targetRow=tr;targetCol=tc;this.delta=delta;this.hold=hold;this.lift=lift;this.edge=edge;this.settle=settle;this.label=label.trim();
 }
}
