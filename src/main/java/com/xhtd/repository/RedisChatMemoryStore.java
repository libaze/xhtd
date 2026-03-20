package com.xhtd.repository;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import java.time.Duration;
import java.util.List;

@Repository
public class RedisChatMemoryStore implements ChatMemoryStore {
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public List<ChatMessage> getMessages(Object o) {
        String messages = stringRedisTemplate.opsForValue().get(o.toString());
        List<ChatMessage> chatMessages = ChatMessageDeserializer.messagesFromJson(messages);
        return chatMessages;
    }

    @Override
    public void updateMessages(Object o, List<ChatMessage> list) {
        String messages = ChatMessageSerializer.messagesToJson(list);
        stringRedisTemplate.opsForValue().set(o.toString(), messages, Duration.ofDays(1));
    }

    @Override
    public void deleteMessages(Object o) {
        stringRedisTemplate.delete(o.toString());
    }
}