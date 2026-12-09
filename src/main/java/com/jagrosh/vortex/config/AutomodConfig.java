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
package com.jagrosh.vortex.config;

import com.jagrosh.vortex.database.managers.AutomodManager.AutomodSettings;

/**
 * AutoModの検査の設定一式。0（dehoistCharacter は空文字）は、その検査が無効であることを表す。
 *
 * @param duplicateStrikeThreshold 同じ内容の投稿が何回目からストライクになるか
 * @param duplicateDeleteThreshold 同じ内容の投稿が何回目から削除されるか
 * @param dehoistCharacter         この文字以下で始まる名前を直す。無効なら空文字
 * @param raidJoins                自動レイドモードが発動する参加の数（raidSeconds 秒の間に）
 */
public record AutomodConfig(int inviteStrikes, int referralStrikes, int copypastaStrikes, int everyoneStrikes,
        int maxLines, int maxMentions, int maxRoleMentions,
        int duplicateStrikes, int duplicateDeleteThreshold, int duplicateStrikeThreshold,
        String dehoistCharacter, int raidJoins, int raidSeconds, boolean resolveLinks)
{
    public static AutomodConfig from(AutomodSettings settings)
    {
        return new AutomodConfig(settings.inviteStrikes, settings.refStrikes, settings.copypastaStrikes, settings.everyoneStrikes,
                settings.maxLines, settings.maxMentions, settings.maxRoleMentions,
                settings.dupeStrikes, settings.dupeDeleteThresh, settings.dupeStrikeThresh,
                settings.dehoistChar == (char)0 ? "" : String.valueOf(settings.dehoistChar),
                settings.raidmodeNumber, settings.raidmodeTime, settings.resolveUrls);
    }
    
    public AutomodConfig withInviteStrikes(int strikes)
    {
        return new AutomodConfig(strikes, referralStrikes, copypastaStrikes, everyoneStrikes, maxLines, maxMentions, maxRoleMentions,
                duplicateStrikes, duplicateDeleteThreshold, duplicateStrikeThreshold, dehoistCharacter, raidJoins, raidSeconds, resolveLinks);
    }
    
    public AutomodConfig withReferralStrikes(int strikes)
    {
        return new AutomodConfig(inviteStrikes, strikes, copypastaStrikes, everyoneStrikes, maxLines, maxMentions, maxRoleMentions,
                duplicateStrikes, duplicateDeleteThreshold, duplicateStrikeThreshold, dehoistCharacter, raidJoins, raidSeconds, resolveLinks);
    }
    
    public AutomodConfig withCopypastaStrikes(int strikes)
    {
        return new AutomodConfig(inviteStrikes, referralStrikes, strikes, everyoneStrikes, maxLines, maxMentions, maxRoleMentions,
                duplicateStrikes, duplicateDeleteThreshold, duplicateStrikeThreshold, dehoistCharacter, raidJoins, raidSeconds, resolveLinks);
    }
    
    public AutomodConfig withEveryoneStrikes(int strikes)
    {
        return new AutomodConfig(inviteStrikes, referralStrikes, copypastaStrikes, strikes, maxLines, maxMentions, maxRoleMentions,
                duplicateStrikes, duplicateDeleteThreshold, duplicateStrikeThreshold, dehoistCharacter, raidJoins, raidSeconds, resolveLinks);
    }
    
    public AutomodConfig withMaxLines(int lines)
    {
        return new AutomodConfig(inviteStrikes, referralStrikes, copypastaStrikes, everyoneStrikes, lines, maxMentions, maxRoleMentions,
                duplicateStrikes, duplicateDeleteThreshold, duplicateStrikeThreshold, dehoistCharacter, raidJoins, raidSeconds, resolveLinks);
    }
    
    public AutomodConfig withMaxMentions(int users, int roles)
    {
        return new AutomodConfig(inviteStrikes, referralStrikes, copypastaStrikes, everyoneStrikes, maxLines, users, roles,
                duplicateStrikes, duplicateDeleteThreshold, duplicateStrikeThreshold, dehoistCharacter, raidJoins, raidSeconds, resolveLinks);
    }
    
    public AutomodConfig withDuplicates(int strikes, int deleteThreshold, int strikeThreshold)
    {
        return new AutomodConfig(inviteStrikes, referralStrikes, copypastaStrikes, everyoneStrikes, maxLines, maxMentions, maxRoleMentions,
                strikes, deleteThreshold, strikeThreshold, dehoistCharacter, raidJoins, raidSeconds, resolveLinks);
    }
    
    public AutomodConfig withDehoistCharacter(String character)
    {
        return new AutomodConfig(inviteStrikes, referralStrikes, copypastaStrikes, everyoneStrikes, maxLines, maxMentions, maxRoleMentions,
                duplicateStrikes, duplicateDeleteThreshold, duplicateStrikeThreshold, character, raidJoins, raidSeconds, resolveLinks);
    }
    
    public AutomodConfig withAutoRaid(int joins, int seconds)
    {
        return new AutomodConfig(inviteStrikes, referralStrikes, copypastaStrikes, everyoneStrikes, maxLines, maxMentions, maxRoleMentions,
                duplicateStrikes, duplicateDeleteThreshold, duplicateStrikeThreshold, dehoistCharacter, joins, seconds, resolveLinks);
    }
    
    public AutomodConfig withResolveLinks(boolean enabled)
    {
        return new AutomodConfig(inviteStrikes, referralStrikes, copypastaStrikes, everyoneStrikes, maxLines, maxMentions, maxRoleMentions,
                duplicateStrikes, duplicateDeleteThreshold, duplicateStrikeThreshold, dehoistCharacter, raidJoins, raidSeconds, enabled);
    }
    
    /**
     * @return 違反した人にストライクを与える検査が、1つでも有効ならtrue
     */
    public boolean givesStrikes()
    {
        return inviteStrikes > 0 || referralStrikes > 0 || copypastaStrikes > 0 || everyoneStrikes > 0 
                || maxLines > 0 || maxMentions > 0 || maxRoleMentions > 0 || duplicateStrikes > 0;
    }
}
