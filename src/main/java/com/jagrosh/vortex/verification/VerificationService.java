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

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.database.managers.VerificationRecordManager;
import com.jagrosh.vortex.i18n.Localizer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.UserSnowflake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Webページでの認証。Discordでログインした人に、サーバーが決めたロールを付ける。
 * 同じ端末やIPアドレスから別のアカウントが既に認証していれば、サブアカウントとして扱う。
 */
public class VerificationService
{
    private final static Logger LOG = LoggerFactory.getLogger(VerificationService.class);
    /** 認証の記録を残す期間。過ぎた記録は消す */
    public final static Duration RECORD_RETENTION = Duration.ofDays(30);
    private final static String AUDIT_REASON = "Web verification";
    // BANされているかをDiscordに問い合わせる人数の上限。共有の回線で一致が多いとき、認証の応答が遅くなりすぎないようにする
    private final static int MAX_BAN_LOOKUPS = 5;
    
    public enum Outcome
    {
        /** ロールを付けた */
        VERIFIED("verified"),
        /** このサーバーでは認証が無効（ロールが未設定か、ロールが消えている） */
        DISABLED("disabled"),
        /** サーバーのメンバーではない */
        NOT_MEMBER("notMember"),
        /** 同じ端末から、別のアカウントが既に認証している */
        SAME_DEVICE("sameDevice"),
        /** 同じIPアドレスか端末から認証した別のアカウントが、BANされている */
        BANNED_ALT("bannedAlt"),
        /** Botがロールを付けられなかった */
        FAILED("failed");
        
        /** 画面に結果を伝えるための名前 */
        public final String key;
        
        Outcome(String key)
        {
            this.key = key;
        }
    }
    
    private final Vortex vortex;
    private final VerificationHasher hasher;
    
    public VerificationService(Vortex vortex, VerificationHasher hasher)
    {
        this.vortex = vortex;
        this.hasher = hasher;
    }
    
    /**
     * @return 認証に通った人に付けるロール。認証が無効ならnull
     */
    public Role roleOf(Guild guild)
    {
        long roleId = vortex.getDatabase().verificationRoles.getRoleId(guild);
        return roleId == 0 ? null : guild.getRoleById(roleId);
    }
    
    /**
     * @param clientAddress 認証ページを開いた人のIPアドレス。分からなければnull
     * @param deviceToken   その人のブラウザに覚えさせている、ランダムな印
     */
    public Outcome verify(Guild guild, long userId, String clientAddress, String deviceToken)
    {
        Role role = roleOf(guild);
        if(role == null)
            return Outcome.DISABLED;
        Member member;
        try
        {
            member = guild.retrieveMemberById(userId).complete();
        }
        catch(RuntimeException notFound)
        {
            return Outcome.NOT_MEMBER;
        }
        VerificationRecordManager records = vortex.getDatabase().verificationRecords;
        String comparableAddress = ClientAddress.comparable(clientAddress);
        String addressHash = comparableAddress == null ? null : hasher.hash(guild.getIdLong(), "address", comparableAddress);
        String deviceHash = hasher.hash(guild.getIdLong(), "device", deviceToken);
        List<Long> sameDevice = records.otherUsersWithDevice(guild.getIdLong(), userId, deviceHash);
        List<Long> sameAddress = records.otherUsersWithAddress(guild.getIdLong(), userId, addressHash);
        Localizer t = vortex.localizer(guild);
        String who = mention(userId);
        
        // 同じIPアドレスは、家族や寮、携帯の回線でふつうに起きるので、それだけでは断らない。
        // 相手がBANされているとき（BANを逃れるための別アカウント）と、同じ端末のときだけ断る
        Long bannedAlt = firstBanned(guild, sameDevice, sameAddress);
        if(bannedAlt != null)
        {
            vortex.getModLogger().postAlert(guild, t.text("verification.alert.bannedAlt", who, mention(bannedAlt)));
            return Outcome.BANNED_ALT;
        }
        if(!sameDevice.isEmpty())
        {
            vortex.getModLogger().postAlert(guild, t.text("verification.alert.sameDevice", who, mentions(sameDevice)));
            return Outcome.SAME_DEVICE;
        }
        if(!guild.getSelfMember().hasPermission(Permission.MANAGE_ROLES) || !guild.getSelfMember().canInteract(role))
            return Outcome.FAILED;
        try
        {
            guild.addRoleToMember(member, role).reason(AUDIT_REASON).complete();
        }
        catch(RuntimeException failure)
        {
            LOG.warn("Could not add the verified role in " + guild.getId() + ": " + failure);
            return Outcome.FAILED;
        }
        records.save(guild.getIdLong(), userId, addressHash, deviceHash, Instant.now().getEpochSecond());
        if(!sameAddress.isEmpty())
            vortex.getModLogger().postAlert(guild, t.text("verification.alert.sameAddress", who, mentions(sameAddress)));
        return Outcome.VERIFIED;
    }
    
    public void deleteExpiredRecords()
    {
        vortex.getDatabase().verificationRecords.deleteOlderThan(Instant.now().minus(RECORD_RETENTION).getEpochSecond());
    }
    
    /**
     * @return 一致した人のうち、BANされている最初の人のID。いなければnull
     */
    private static Long firstBanned(Guild guild, List<Long> sameDevice, List<Long> sameAddress)
    {
        if(!guild.getSelfMember().hasPermission(Permission.BAN_MEMBERS))
            return null;
        return Stream.concat(sameDevice.stream(), sameAddress.stream()).distinct().limit(MAX_BAN_LOOKUPS)
                .filter(otherUserId -> isBanned(guild, otherUserId)).findFirst().orElse(null);
    }
    
    private static boolean isBanned(Guild guild, long userId)
    {
        try
        {
            guild.retrieveBan(UserSnowflake.fromId(userId)).complete();
            return true;
        }
        catch(RuntimeException notBanned)
        {
            return false;
        }
    }
    
    private static String mention(long userId)
    {
        return "<@" + userId + "> (ID:" + userId + ")";
    }
    
    private static String mentions(List<Long> userIds)
    {
        return String.join(", ", userIds.stream().map(VerificationService::mention).toList());
    }
}
