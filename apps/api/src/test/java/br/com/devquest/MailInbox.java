package br.com.devquest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.awaitility.Awaitility;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;

/** Guarda os e-mails em memória. O envio é assíncrono, por isso quem lê informa quantos espera. */
@Component
@Primary
public class MailInbox implements MailSender {

    private static final Pattern LINK = Pattern.compile("/(?:confirmar-email|nova-senha)#(\\S+)");

    private final List<SimpleMailMessage> messages = new CopyOnWriteArrayList<>();

    @Override
    public void send(SimpleMailMessage... sent) {
        messages.addAll(List.of(sent));
    }

    public List<SimpleMailMessage> to(String email, int expected) {
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> find(email).size() >= expected);
        assertThat(find(email)).hasSize(expected);
        return find(email);
    }

    public static String tokenIn(SimpleMailMessage message) {
        Matcher matcher = LINK.matcher(message.getText());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private List<SimpleMailMessage> find(String email) {
        return messages.stream().filter(message -> List.of(message.getTo()).contains(email)).toList();
    }
}
