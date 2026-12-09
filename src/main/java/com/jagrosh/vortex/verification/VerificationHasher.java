/*
 * Copyright 2026 Masaki Aida.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.jagrosh.vortex.verification;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 認証のときのIPアドレスと端末の印を、元に戻せない形（鍵つきのハッシュ）にする。
 * 生の値は保存しない。IPv4のアドレスは数が少なく、鍵の無いハッシュでは総当たりで戻せるので、鍵を使う。
 */
public class VerificationHasher
{
    private final static String ALGORITHM = "HmacSHA256";
    private final static int KEY_BYTES = 32;
    
    private final byte[] key;
    
    public VerificationHasher(byte[] key)
    {
        this.key = key.clone();
    }
    
    /**
     * @param keyFile 鍵のファイル。無ければ、ランダムな鍵を作って保存する
     */
    public static VerificationHasher withKeyFile(Path keyFile)
    {
        try
        {
            if(!Files.exists(keyFile))
            {
                byte[] created = new byte[KEY_BYTES];
                new SecureRandom().nextBytes(created);
                if(keyFile.getParent() != null)
                    Files.createDirectories(keyFile.getParent());
                Files.write(keyFile, created);
                // 鍵を読めるのは、Botを動かしているユーザーだけにする（POSIXの権限が無いファイルシステムでは、そのままにする）
                if(keyFile.getFileSystem().supportedFileAttributeViews().contains("posix"))
                    Files.setPosixFilePermissions(keyFile, PosixFilePermissions.fromString("rw-------"));
            }
            return new VerificationHasher(Files.readAllBytes(keyFile));
        }
        catch(IOException failure)
        {
            throw new UncheckedIOException(failure);
        }
    }
    
    /**
     * @param guildId サーバーごとに別のハッシュにする（別のサーバーの記録と突き合わせられないようにする）
     * @param kind    何の値か（"address"、"device"）
     */
    public String hash(long guildId, String kind, String value)
    {
        try
        {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(key, ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal((guildId + ":" + kind + ":" + value).getBytes(StandardCharsets.UTF_8)));
        }
        catch(GeneralSecurityException failure)
        {
            throw new IllegalStateException(failure);
        }
    }
}
