package br.com.devquest.identity;

import java.util.Map;
import java.util.UUID;

/**
 * Os dados de uma pessoa que um módulo guarda. Todo módulo com uma tabela ligada a {@code users} tem o seu, e as
 * duas operações da LGPD passam por ele: baixar os dados e excluir a conta.
 */
public interface PersonalData {

    /** As partes do arquivo que a pessoa baixa, com nomes em português. Nunca leva dados de outra pessoa nem gabarito. */
    Map<String, Object> export(UUID user);

    /**
     * Apaga o que identifica a pessoa ou só servia a ela. Fica o que mede as lições, como acertos e notas. Roda na
     * transação que exclui a conta.
     */
    void erase(UUID user);
}
