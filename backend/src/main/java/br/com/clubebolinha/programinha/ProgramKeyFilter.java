package br.com.clubebolinha.programinha;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Autentica a rota do programinha pelo cabeçalho X-Programinha-Key (separado do JWT). Não é bean de propósito:
 * só entra na cadeia de /api/ingest/**.
 */
public class ProgramKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Programinha-Key";
    public static final String AUTHORITY = "PROGRAMINHA";

    private final ProgramKeyService keys;

    public ProgramKeyFilter(ProgramKeyService keys) {
        this.keys = keys;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String presented = req.getHeader(HEADER);
        if (presented != null) {
            keys.authenticate(presented.trim()).ifPresent(u -> {
                var auth = new UsernamePasswordAuthenticationToken(u.getId(), null,
                        List.of(new SimpleGrantedAuthority(AUTHORITY)));
                SecurityContextHolder.getContext().setAuthentication(auth);
            });
        }
        chain.doFilter(req, res);
    }
}
