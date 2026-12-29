package br.com.devquest.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Collection;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;

/**
 * Abre e encerra a sessão. Ela guarda só o id do usuário e os papéis: quem mudar um papel precisa
 * encerrar as sessões da pessoa para a mudança valer.
 */
@Component
class Sessions {

    private final SecurityContextRepository contexts;
    private final CsrfTokenRepository csrfTokens;
    private final FindByIndexNameSessionRepository<?> stored;

    Sessions(SecurityContextRepository contexts, CsrfTokenRepository csrfTokens,
            FindByIndexNameSessionRepository<?> stored) {
        this.contexts = contexts;
        this.csrfTokens = csrfTokens;
        this.stored = stored;
    }

    void open(UUID userId, Collection<Role> roles, HttpServletRequest request, HttpServletResponse response) {
        // Uma sessão que já existia no navegador não é aproveitada, nem o código nem o conteúdo.
        HttpSession previous = request.getSession(false);
        if (previous != null) {
            previous.invalidate();
        }
        var authorities = roles.stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role.name())).toList();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(userId.toString(), null, authorities));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        renewCsrfToken(request, response);
    }

    void close(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        renewCsrfToken(request, response);
    }

    /** Tira a conta de todos os aparelhos. Vale já no próximo pedido de cada um. */
    void closeAll(UUID userId) {
        stored.findByPrincipalName(userId.toString()).keySet().forEach(stored::deleteById);
    }

    private void renewCsrfToken(HttpServletRequest request, HttpServletResponse response) {
        csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
    }
}
