/*
 * Copyright 2016-2021 John Grosh (jagrosh).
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
package com.jagrosh.vortex.commands;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.i18n.Localizer;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.InteractionContextType;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * モデレーターロールか、指定の権限を持つ人だけが使えるコマンドの共通部分。
 */
public abstract class ModeratorCommand implements SlashCommand
{
    private final static Logger LOG = LoggerFactory.getLogger(ModeratorCommand.class);
    
    protected final Vortex vortex;
    private final Permission[] requiredPermissions;
    
    /**
     * @param requiredPermissions モデレーターロールを持たない人に必要な権限（すべて必要）
     */
    protected ModeratorCommand(Vortex vortex, Permission... requiredPermissions)
    {
        this.vortex = vortex;
        this.requiredPermissions = requiredPermissions;
    }
    
    /**
     * @return サーバー内専用で、必要な権限を既定の権限にしたコマンドの定義。引数は呼び出し側で足す
     */
    protected SlashCommandData guildCommand(String name, String description)
    {
        return Commands.slash(name, description)
                .setContexts(InteractionContextType.GUILD)
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(requiredPermissions));
    }

    @Override
    public boolean isAllowed(SlashCommandInteractionEvent event)
    {
        return CommandAccess.isModerator(vortex, event.getMember(), event.getGuildChannel(), requiredPermissions);
    }
    
    /**
     * @return コマンドが使われたサーバーの言語で、応答の文を取り出す口
     */
    protected Localizer text(SlashCommandInteractionEvent event)
    {
        return vortex.localizer(event.getGuild());
    }
    
    /**
     * 応答を保留済みのコマンドの続きを、別スレッドで実行する（履歴の取得のように待ちの長い処理のため）。
     * 途中で例外が出ても応答が保留のまま残らないよう、エラーを応答する。
     */
    protected void runDeferred(SlashCommandInteractionEvent event, Runnable work)
    {
        vortex.getThreadpool().execute(() -> 
        {
            try
            {
                work.run();
            }
            catch(RuntimeException failure)
            {
                LOG.error("Exception in command /" + event.getName(), failure);
                event.getHook().sendMessage(Replies.error(text(event).text("command.unexpectedError"))).queue();
            }
        });
    }
    
    /**
     * @return Botに権限が足りなければ、その旨を応答してfalse
     */
    protected boolean ensureBotPermissions(SlashCommandInteractionEvent event, Permission... permissions)
    {
        if(event.getGuild().getSelfMember().hasPermission(event.getGuildChannel(), permissions))
            return true;
        event.reply(Replies.error(text(event).text("command.botNeedsPermissions", CommandAccess.listPermissions(permissions))))
                .setEphemeral(true).queue();
        return false;
    }
}
