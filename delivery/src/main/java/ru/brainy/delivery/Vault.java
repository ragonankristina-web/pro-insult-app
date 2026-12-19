package ru.brainy.delivery;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Vault {
    private static final String ALIAS="brainy.delivery.v1";
    private final SharedPreferences data;
    Vault(Context context){data=context.getSharedPreferences("access",Context.MODE_PRIVATE);}
    private SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    boolean configured(String network){return data.contains(network);}
    void clear(String network){data.edit().remove(network).apply();}
    void save(String network,String token)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key());
        cipher.updateAAD(network.getBytes(StandardCharsets.UTF_8));
        byte[] ciphertext=cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
        String value=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+"."+Base64.encodeToString(ciphertext,Base64.NO_WRAP);
        if(!data.edit().putString(network,value).commit())throw new java.io.IOException();
    }
    String read(String network)throws Exception{
        String encoded=data.getString(network,"");
        int split=encoded.indexOf('.');
        if(split<0)throw new IllegalStateException();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(encoded.substring(0,split),Base64.NO_WRAP)));
        cipher.updateAAD(network.getBytes(StandardCharsets.UTF_8));
        return new String(cipher.doFinal(Base64.decode(encoded.substring(split+1),Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
}
