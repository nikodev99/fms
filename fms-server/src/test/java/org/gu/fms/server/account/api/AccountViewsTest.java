package org.gu.fms.server.account.api;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class AccountViewsTest {

    @Test
    void emailIsMaskedButRecognisable() {
        assertEquals("j•••a@exemple.cg", AccountViews.maskEmail("jean.mabiala@exemple.cg"));
        assertEquals("j•••@exemple.cg", AccountViews.maskEmail("jo@exemple.cg"));
        assertEquals("•••", AccountViews.maskEmail("pas-une-adresse"));
    }
}
