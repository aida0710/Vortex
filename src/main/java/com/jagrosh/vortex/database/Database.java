/*
 * Copyright 2017 John Grosh (john.a.grosh@gmail.com).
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
package com.jagrosh.vortex.database;

import com.jagrosh.easysql.DatabaseConnector;
import com.jagrosh.vortex.database.managers.*;

/**
 *
 * @author John Grosh (john.a.grosh@gmail.com)
 */
public class Database extends DatabaseConnector
{
    public final AutomodManager automod; // automod settings
    public final GuildSettingsDataManager settings; // logs and other settings
    public final IgnoreManager ignores; // ignored roles and channels
    public final AuditCacheManager auditcache; // cache of latest audit logs
    public final StrikeManager strikes; // strike counts for members
    public final PunishmentManager actions; // strike punishment settings
    public final TempMuteManager tempmutes;
    public final TempBanManager tempbans;
    public final TempSlowmodeManager tempslowmodes;
    public final InviteWhitelistManager inviteWhitelist;
    public final FilterManager filters;
    public final LockdownManager lockdowns; // ロックダウン中のチャンネル
    public final ProtectionManager protection; // 参加時の検査・ハニーポット・サーバー破壊の検知の設定
    public final GuildToggleManager toggles; // 有効・無効を切り替えるだけの機能
    public final VerificationRoleManager verificationRoles; // 認証に通った人に付けるロール
    public final VerificationRecordManager verificationRecords; // 認証の記録（サブアカウントの判定用）
    public final SpamRuleManager spamRules; // 追加の検査（絵文字の数など）の設定
    
    public Database(String host, String user, String pass) throws Exception
    {
        super(host, user, pass);
        
        automod = new AutomodManager(this);
        settings = new GuildSettingsDataManager(this);
        ignores = new IgnoreManager(this);
        auditcache = new AuditCacheManager(this);
        strikes = new StrikeManager(this);
        actions = new PunishmentManager(this);
        tempmutes = new TempMuteManager(this);
        tempbans = new TempBanManager(this);
        tempslowmodes = new TempSlowmodeManager(this);
        inviteWhitelist = new InviteWhitelistManager(this);
        filters = new FilterManager(this);
        spamRules = new SpamRuleManager(this);
        lockdowns = new LockdownManager(this);
        protection = new ProtectionManager(this);
        toggles = new GuildToggleManager(this);
        verificationRoles = new VerificationRoleManager(this);
        verificationRecords = new VerificationRecordManager(this);
        
        init();
    }
}
