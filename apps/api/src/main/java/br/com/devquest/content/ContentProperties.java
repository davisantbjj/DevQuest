package br.com.devquest.content;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("devquest.content")
record ContentProperties(Path assetsDir, boolean allowSelfReview) {
}
