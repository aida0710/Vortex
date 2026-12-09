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

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;

/**
 * 認証ページを開いた人の、インターネット側のIPアドレスの取り出しと、照合のための正規化。
 */
public final class ClientAddress
{
    // IPv6は、1つの回線に /64 のまとまりが割り当てられるので、その単位で同じ回線とみなす
    private final static int IPV6_NETWORK_BYTES = 8;
    
    private ClientAddress() {}
    
    /**
     * @param remoteAddress  このサーバーに直接つないできた相手のアドレス
     * @param forwardedFor   X-Forwarded-For ヘッダーの値。無ければnull
     * @param trustedProxies 手前に置いているリバースプロキシの段数（nginxだけなら1、CDNとnginxなら2）。0なら X-Forwarded-For を使わない
     * @return 利用者のアドレス。X-Forwarded-For の、信頼するプロキシが書き足した分だけを信じる
     *         （それより左は、利用者が自由に書けるので信じない）
     */
    public static String of(String remoteAddress, String forwardedFor, int trustedProxies)
    {
        if(trustedProxies <= 0 || forwardedFor == null || forwardedFor.isBlank())
            return remoteAddress;
        List<String> hops = Arrays.stream(forwardedFor.split(",")).map(String::trim).filter(hop -> !hop.isEmpty()).toList();
        int clientIndex = hops.size() - trustedProxies;
        return clientIndex < 0 ? remoteAddress : hops.get(clientIndex);
    }
    
    /**
     * @return 同じ回線かどうかを比べるための表記。IPv4はそのまま、IPv6は先頭の /64。
     *         インターネットのアドレスでない（プライベート、ループバックなど）か、読み取れなければnull。
     *         nullのアドレスは、記録も照合もしない（プロキシの設定が違っていて全員が同じアドレスに見える、という事故で、全員を同じ人と扱わないため）
     */
    public static String comparable(String address)
    {
        InetAddress parsed = parse(address);
        if(parsed == null || parsed.isLoopbackAddress() || parsed.isSiteLocalAddress() || parsed.isLinkLocalAddress() 
                || parsed.isAnyLocalAddress() || parsed.isMulticastAddress() || isUniqueLocal(parsed))
            return null;
        if(!(parsed instanceof Inet6Address))
            return parsed.getHostAddress();
        StringBuilder network = new StringBuilder();
        byte[] bytes = parsed.getAddress();
        for(int i = 0; i < IPV6_NETWORK_BYTES; i += 2)
            network.append(String.format("%02x%02x:", bytes[i], bytes[i + 1]));
        return network + ":/64";
    }
    
    private static InetAddress parse(String address)
    {
        // 名前を引きに行かないよう、数字と記号だけのアドレスの表記に限る
        if(address == null || !address.matches("[0-9a-fA-F:.]+"))
            return null;
        try
        {
            return InetAddress.getByName(address);
        }
        catch(UnknownHostException invalid)
        {
            return null;
        }
    }
    
    /** IPv6のプライベートなアドレス（fc00::/7） */
    private static boolean isUniqueLocal(InetAddress address)
    {
        return address instanceof Inet6Address && (address.getAddress()[0] & 0xFE) == 0xFC;
    }
}
