package com.krikbuzz.backend.config;

import com.krikbuzz.backend.service.MatchHubService;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
public class RedisConfig {
    @Bean
    RedisMessageListenerContainer frameListener(RedisConnectionFactory factory, MatchHubService hub) {
        var container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.setTaskExecutor(Executors.newSingleThreadExecutor()); // keeps frames in order
        container.setSubscriptionExecutor(new SimpleAsyncTaskExecutor());
        container.addMessageListener(
            (message, pattern) -> hub.onRedisMessage(new String(message.getBody(), StandardCharsets.UTF_8)),
            new ChannelTopic(MatchHubService.CHANNEL));
        return container;
    }
}
