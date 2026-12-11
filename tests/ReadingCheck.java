package dev.budlog;

import java.io.*;

public class ReadingCheck {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    static byte[] hex(String s) {
        byte[] b=new byte[s.length()/2];
        for(int i=0;i<b.length;i++) b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);
        return b;
    }
    static int[] decode(byte[] b) throws IOException {
        return Reading.buds(new DataInputStream(new ByteArrayInputStream(b)));
    }
    public static void main(String[] args) throws Exception {
        byte[] air=hex("071901132075aab9310004679a57dfbef69052b0041f8d89daf49e");
        int[] data=Reading.air(air);
        check(data[0]==90 && data[1]==100 && data[2]==100);
        air[6]=0x25; air[7]=0x0f;
        data=Reading.air(air);
        check(data[0]==-1 && data[1]==20 && data[2]==50);
        air[5]=0;
        data=Reading.air(air);
        check(data[1]==50 && data[2]==20);
        air[4]=0x21;
        check(Reading.air(air)==null && Reading.air(new byte[4])==null);
        byte[] buds=hex("fd411061040d4659010111000000ff220100670167010700049a00020410000000001102000000000000000000000000000000000101000000ff01010000000c00013825dd");
        data=decode(buds);
        check(data[0]==0 && data[1]==89 && data[2]==70);
        buds[6]^=1;
        check(decode(buds)==null);
        check(Reading.color(50)==Reading.color(21) && Reading.color(51)!=Reading.color(50));
        check(Reading.color(20)==Reading.color(0) && Reading.color(20)!=Reading.color(21));
        check(Reading.age(3600000).equals("<1h") && Reading.age(3600001).equals("1h") && Reading.age(7200000).equals("2h"));
        System.out.println("Protocol, color and time checks passed.");
    }
}
