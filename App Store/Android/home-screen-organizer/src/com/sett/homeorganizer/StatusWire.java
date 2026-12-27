package com.sett.homeorganizer;

import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

public final class StatusWire {
    public static final int PORT=42178;
    public static final String TYPE="_hso-status._tcp.";
    private static final SecureRandom RANDOM=new SecureRandom();
    private StatusWire(){}
    public static byte[] random(int n){byte[] b=new byte[n];RANDOM.nextBytes(b);return b;}
    public static String newCode(){
        String alphabet="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder s=new StringBuilder();
        for(int i=0;i<12;i++)s.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        return s.toString();
    }
    public static String normalize(String code){return code.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");}
    static byte[] key(String code)throws GeneralSecurityException{
        String c=normalize(code);if(c.length()!=12)throw new GeneralSecurityException("Enter the 12-character pairing code");
        return MessageDigest.getInstance("SHA-256").digest(c.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    static byte[] proof(String code,byte[] challenge)throws GeneralSecurityException{
        Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key(code),"HmacSHA256"));return mac.doFinal(challenge);
    }
    static byte[] crypt(int mode,String code,byte[] nonce,byte[] aad,byte[] data)throws GeneralSecurityException{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(mode,new SecretKeySpec(key(code),"AES"),new GCMParameterSpec(128,nonce));c.updateAAD(aad);return c.doFinal(data);
    }
    public static boolean serve(InputStream input,OutputStream output,String code,String status)throws IOException,GeneralSecurityException{
        DataInputStream in=new DataInputStream(input);DataOutputStream out=new DataOutputStream(output);
        byte[] challenge=random(16);out.write(challenge);out.flush();
        byte[] received=new byte[32];in.readFully(received);
        boolean ok=MessageDigest.isEqual(received,proof(code,challenge));out.writeBoolean(ok);
        if(!ok){out.flush();return false;}
        byte[] nonce=random(12),payload=crypt(Cipher.ENCRYPT_MODE,code,nonce,challenge,status.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        out.write(nonce);out.writeInt(payload.length);out.write(payload);out.flush();return true;
    }
    public static String read(InputStream input,OutputStream output,String code)throws IOException,GeneralSecurityException{
        DataInputStream in=new DataInputStream(input);DataOutputStream out=new DataOutputStream(output);
        byte[] challenge=new byte[16];in.readFully(challenge);out.write(proof(code,challenge));out.flush();
        if(!in.readBoolean())throw new GeneralSecurityException("Pairing code not accepted");
        byte[] nonce=new byte[12];in.readFully(nonce);int n=in.readInt();
        if(n<16||n>65536)throw new IOException("Invalid status size");
        byte[] payload=new byte[n];in.readFully(payload);
        return new String(crypt(Cipher.DECRYPT_MODE,code,nonce,challenge,payload),java.nio.charset.StandardCharsets.UTF_8);
    }
}
