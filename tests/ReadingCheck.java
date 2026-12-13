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
        Reading.BudsStatus status=Reading.buds(new DataInputStream(new ByteArrayInputStream(b)));
        return status==null ? null : status.levels;
    }
    public static void main(String[] args) throws Exception {
        byte[] direct=hex("04000400040003020149020004015b02000801270100");
        check(java.util.Arrays.equals(Reading.direct(direct,direct.length),new int[]{39,73,91}));
        check(Reading.direct(direct,direct.length-1)==null);
        direct[9]=127;
        direct[15]=4;
        check(java.util.Arrays.equals(Reading.direct(direct,direct.length),new int[]{39,-1,-1}));
        direct[19]=(byte)255;
        check(Reading.direct(direct,direct.length)==null);
        byte[] air=hex("071901132075aab9310004679a57dfbef69052b0041f8d89daf49e");
        int[] data=Reading.air(air);
        check(data[0]==90 && data[1]==100 && data[2]==100);
        byte[] multi=new byte[air.length+3];
        multi[0]=0x10; multi[1]=1; multi[2]=0;
        System.arraycopy(air,0,multi,3,air.length);
        check(java.util.Arrays.equals(data,Reading.air(multi)));
        multi[1]=(byte)0xff;
        check(Reading.air(multi)==null);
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
        check(data[0]==-1 && data[1]==89 && data[2]==70);
        // Right in ear, left offline with zero placeholder. Case not reported.
        data=decode(hex("fd0a1060010041000001ff21a3dd"));
        check(data[0]==-1 && data[1]==65 && data[2]==-1);
        // Later left-only status: missing right must not become zero.
        data=decode(hex("fd0a10600157ff00001064f2f8dd"));
        check(data[0]==100 && data[1]==-1 && data[2]==87);
        buds[6]^=1;
        check(decode(buds)==null);
        check(Reading.color(50)==Reading.color(21) && Reading.color(51)!=Reading.color(50));
        check(Reading.color(20)==Reading.color(0) && Reading.color(20)!=Reading.color(21));
        check(Reading.age(24*Reading.HOUR-1).equals("23h"));
        check(Reading.age(24*Reading.HOUR).equals("1d") && Reading.age(49*Reading.HOUR).equals("2d"));
        check(Reading.age(600000).isEmpty() && Reading.age(3600000).isEmpty() && Reading.age(3600001).equals("1h") && Reading.age(7200000).equals("2h"));
        long now=100*Reading.HOUR;
        check(Reading.caseAge(now,0,true).isEmpty());
        check(Reading.caseAge(now,now-Reading.HOUR,true).isEmpty());
        check(Reading.caseAge(now,now-17*Reading.HOUR,true).equals("17h"));
        check(Reading.caseAge(now,now-24*Reading.HOUR,true).equals("1d"));
        check(Reading.caseAge(now,now-24*Reading.HOUR,false).isEmpty());
        System.out.println("Protocol, color and time checks passed.");
    }
}
