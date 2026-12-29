package br.com.devquest.content;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Locale;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.parser.Parser;

/** Markdown sem HTML, sem imagem e só com links http, https e mailto. Dentro de código, vale tudo. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Markdown.Validator.class)
@interface Markdown {

    String message() default "Texto inválido.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<Markdown, String> {

        private static final Parser PARSER = Parser.builder().build();

        @Override
        public boolean isValid(String text, ConstraintValidatorContext context) {
            // Acima do limite, quem recusa é o @Size.
            if (text == null || text.length() > ContentBlock.MAX_TEXT) {
                return true;
            }
            Problems problems = new Problems();
            PARSER.parse(text).accept(problems);
            if (problems.found == null) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(problems.found).addConstraintViolation();
            return false;
        }
    }

    /** Guarda o primeiro problema encontrado. */
    class Problems extends AbstractVisitor {

        private String found;

        @Override
        public void visit(HtmlBlock html) {
            html();
        }

        @Override
        public void visit(HtmlInline html) {
            html();
        }

        @Override
        public void visit(Image image) {
            report("Para pôr uma imagem na lição, use um bloco de imagem.");
        }

        @Override
        public void visit(Link link) {
            String url = link.getDestination().toLowerCase(Locale.ROOT);
            if (!url.startsWith("https://") && !url.startsWith("http://") && !url.startsWith("mailto:")) {
                report("Os links precisam começar com https://, http:// ou mailto:.");
            }
            visitChildren(link);
        }

        private void html() {
            report("HTML não é aceito. Para mostrar uma tag, escreva-a entre crases: `<p>`.");
        }

        private void report(String problem) {
            if (found == null) {
                found = problem;
            }
        }
    }
}
