package br.com.devquest.identity;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envia os e-mails da conta depois que a transação termina e fora do pedido: a resposta leva o mesmo
 * tempo para e-mail novo ou repetido. Os textos não repetem o nome digitado no cadastro, porque
 * qualquer pessoa pode se cadastrar com o e-mail de outra e escrever ali o que quiser.
 */
@Component
class AccountMailer {

    private static final Logger log = LoggerFactory.getLogger(AccountMailer.class);

    /** Um e-mail a enviar. O endereço e o token ficam fora do texto do objeto e, portanto, do log. */
    record Message(UUID userId, String to, String subject, String text) {

        @Override
        public String toString() {
            return "Message[userId=" + userId + "]";
        }
    }

    private final MailSender sender;
    private final IdentityProperties properties;

    AccountMailer(MailSender sender, IdentityProperties properties) {
        this.sender = sender;
        this.properties = properties;
    }

    Message confirmation(UUID userId, String email, String token) {
        return new Message(userId, email, "Confirme seu e-mail no DevQuest", """
                Olá!

                Para ativar sua conta no DevQuest, abra este link:

                %s

                Ele vale por 24 horas e funciona uma vez só.

                Se você não criou uma conta, ignore este e-mail.
                """.formatted(confirmationLink(token)));
    }

    Message repeatedWhilePending(UUID userId, String email, String token) {
        return new Message(userId, email, "Confirme seu e-mail no DevQuest", """
                Olá!

                Alguém tentou criar uma conta no DevQuest com este e-mail, mas já existe um cadastro \
                esperando confirmação. Se foi você, abra este link para ativar a conta:

                %s

                Ele vale por 24 horas e funciona uma vez só. A senha é a do primeiro cadastro.

                Se não foi você, ignore este e-mail.
                """.formatted(confirmationLink(token)));
    }

    Message alreadyRegistered(UUID userId, String email) {
        return new Message(userId, email, "Você já tem conta no DevQuest", """
                Olá!

                Alguém tentou criar uma conta no DevQuest com este e-mail, mas ela já existe. Se foi \
                você, entre por aqui:

                %s/entrar

                Se não foi você, ignore este e-mail. Nada mudou na sua conta.
                """.formatted(properties.webUrl()));
    }

    Message passwordReset(UUID userId, String email, String token) {
        return new Message(userId, email, "Crie uma nova senha no DevQuest", """
                Olá!

                Para criar uma nova senha no DevQuest, abra este link:

                %s/nova-senha#%s

                Ele vale por 30 minutos e funciona uma vez só.

                Se você não pediu isso, ignore este e-mail. Sua conta continua como está.
                """.formatted(properties.webUrl(), token));
    }

    Message passwordChanged(UUID userId, String email) {
        return new Message(userId, email, "Sua senha do DevQuest mudou", """
                Olá!

                A senha da sua conta no DevQuest acabou de mudar, e a conta saiu de todos os aparelhos.

                Se não foi você, crie outra senha agora:

                %s/recuperar-senha
                """.formatted(properties.webUrl()));
    }

    Message googleLinked(UUID userId, String email) {
        return new Message(userId, email, "O Google foi ligado à sua conta no DevQuest", """
                Olá!

                Alguém entrou no DevQuest com a conta do Google deste e-mail. A partir de agora, dá para \
                entrar pelo Google ou com a senha.

                Se não foi você, proteja sua conta do Google e fale com quem cuida do DevQuest.
                """);
    }

    Message accountDeleted(UUID userId, String email) {
        return new Message(userId, email, "Sua conta no DevQuest foi excluída", """
                Olá!

                Sua conta no DevQuest foi excluída, como pedido, e seus dados pessoais foram apagados. Isso \
                não pode ser desfeito.

                Se quiser voltar um dia, é só criar uma conta nova.
                """);
    }

    /** O token vai depois do #, parte do endereço que o navegador não envia a nenhum servidor. */
    private String confirmationLink(String token) {
        return properties.webUrl() + "/confirmar-email#" + token;
    }

    @Async
    @TransactionalEventListener
    public void send(Message message) {
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(properties.mailFrom());
        mail.setTo(message.to());
        mail.setSubject(message.subject());
        mail.setText(message.text());
        try {
            sender.send(mail);
        } catch (MailException ex) {
            // A mensagem da exceção pode conter o endereço; o tipo basta para investigar.
            log.error("E-mail não enviado para o usuário {}: {}", message.userId(), ex.getClass().getSimpleName());
        }
    }
}
