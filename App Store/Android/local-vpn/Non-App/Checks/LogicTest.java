import com.chads.localvpn.dns.*;
import java.util.*;
public class LogicTest {
 public static void main(String[] args){
  DomainRules rules=new DomainRules("Example.com\n*.tracker.net\n");
  assert rules.blocks("www.example.com."); assert rules.blocks("TRACKER.NET"); assert !rules.blocks("notexample.com"); assert !rules.blocks("example.com.evil.net");
  byte[] q={1,2,1,0,0,1,0,0,0,0,0,0,7,'e','x','a','m','p','l','e',3,'c','o','m',0,0,1,0,1};
  DnsMessage m=DnsMessage.parse(q); assert m!=null; assert m.name.equals("example.com"); assert m.failure(q,3)[3]==(byte)0x83; assert DnsMessage.parse(Arrays.copyOf(q,15))==null;
  byte[] packet=new byte[q.length+28];packet[0]=0x45;packet[9]=17;packet[12]=10;packet[15]=1;packet[16]=10;packet[17]=77;packet[19]=2;
  DnsMessage.put16(packet,2,packet.length);DnsMessage.put16(packet,20,12345);DnsMessage.put16(packet,22,53);DnsMessage.put16(packet,24,q.length+8);System.arraycopy(q,0,packet,28,q.length);
  Ipv4DnsPacket p=Ipv4DnsPacket.parse(packet,packet.length);assert p!=null;byte[] reply=p.response(m.failure(q,3));assert DnsMessage.u16(reply,20)==53;assert DnsMessage.u16(reply,22)==12345;assert reply[12]==10&&reply[13]==77;assert DnsMessage.u16(reply,2)==reply.length;
  packet[19]=3;assert Ipv4DnsPacket.parse(packet,packet.length)==null;
  System.out.println("DNS rule, message and packet assertions passed");
 }
}
