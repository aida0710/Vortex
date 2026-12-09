/*
 * Copyright 2018 John Grosh (jagrosh).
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
package com.jagrosh.vortex.web;

import com.typesafe.config.Config;

/**
 * Webの設定画面の動かし方。
 *
 * @param publicUrl       利用者がブラウザで開くURL（末尾の / なし）。Discordログインの戻り先はここに /auth/callback を足したもの
 * @param staticDirectory ビルドした画面のファイル（index.html など）を置いたディレクトリ
 *
 * @param trustedProxies 手前に置いているリバースプロキシの段数。利用者のIPアドレスを X-Forwarded-For から読むのに使う（認証ページ）
 */
public record WebConfig(boolean enabled, int port, String publicUrl, String clientId, String clientSecret, String staticDirectory,
        int trustedProxies)
{
    public static WebConfig from(Config config)
    {
        String publicUrl = config.getString("web.public-url");
        return new WebConfig(config.getBoolean("web.enabled"), config.getInt("web.port"),
                publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl,
                config.getString("web.discord-client-id"), config.getString("web.discord-client-secret"),
                config.getString("web.static-directory"), config.getInt("web.trusted-proxies"));
    }
    
    public String redirectUri()
    {
        return publicUrl + "/auth/callback";
    }
    
    /**
     * @return Cookieに Secure を付けるべきならtrue（HTTPSで公開しているとき）
     */
    public boolean isHttps()
    {
        return publicUrl.startsWith("https://");
    }
}
