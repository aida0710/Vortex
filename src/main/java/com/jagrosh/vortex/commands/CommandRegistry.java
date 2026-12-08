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
package com.jagrosh.vortex.commands;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.events.GenericEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.EventListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * スラッシュコマンドをDiscordへ登録し、届いた実行を各コマンドへ渡す。
 */
public class CommandRegistry implements EventListener
{
    private final static Logger LOG = LoggerFactory.getLogger(CommandRegistry.class);
    
    private final Map<String,SlashCommand> commandsByName = new LinkedHashMap<>();
    
    public CommandRegistry(List<SlashCommand> commands)
    {
        commands.forEach(command -> commandsByName.put(command.data().getName(), command));
    }

    @Override
    public void onEvent(GenericEvent event)
    {
        if(event instanceof ReadyEvent ready)
            registerCommands(ready);
        else if(event instanceof SlashCommandInteractionEvent interaction)
            onSlashCommand(interaction);
    }
    
    /**
     * コマンドの定義はBot全体で1つなので、最初のシャードが接続したときに1回だけ登録する。
     */
    private void registerCommands(ReadyEvent event)
    {
        if(event.getJDA().getShardInfo().getShardId() != 0)
            return;
        event.getJDA().updateCommands()
                .addCommands(commandsByName.values().stream().map(SlashCommand::data).collect(Collectors.toList()))
                .queue(registered -> LOG.info("Registered " + registered.size() + " slash commands"),
                        failure -> LOG.error("Failed to register slash commands", failure));
    }
    
    private void onSlashCommand(SlashCommandInteractionEvent event)
    {
        SlashCommand command = commandsByName.get(event.getName());
        if(command == null)
            return;
        if(!event.isFromGuild())
        {
            event.reply(Replies.error("This command is not available in Direct Messages!")).setEphemeral(true).queue();
            return;
        }
        if(!command.isAllowed(event))
        {
            event.reply(Replies.error("You do not have permission to use this command.")).setEphemeral(true).queue();
            return;
        }
        try
        {
            command.execute(event);
        }
        catch(RuntimeException ex)
        {
            LOG.error("Exception in command /" + event.getName(), ex);
            String message = Replies.error("An unexpected error occurred.");
            if(event.isAcknowledged())
                event.getHook().sendMessage(message).queue();
            else
                event.reply(message).setEphemeral(true).queue();
        }
    }
}
