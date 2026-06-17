package com.epsi.tp;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class UserServiceTest {

    @Test
    public void testLoginAdminSuccess() {
        UserService userService = new UserService();
        assertDoesNotThrow(() -> userService.login("admin", "admin"));
    }

    @Test
    public void testLoginInvalidCredentials() {
        UserService userService = new UserService();
        assertDoesNotThrow(() -> userService.login("hacker", "wrongpassword"));
    }

    @Test
    public void testComplexMethodAllPositive() {
        UserService userService = new UserService();
        assertEquals("Tous positifs", userService.complexMethod(1, 1, 1));
    }

    @Test
    public void testComplexMethodCNegative() {
        UserService userService = new UserService();
        assertEquals("C est négatif", userService.complexMethod(1, 1, -1));
    }

    @Test
    public void testComplexMethodBNegative() {
        UserService userService = new UserService();
        assertEquals("B est négatif", userService.complexMethod(1, -1, 1));
    }

    @Test
    public void testComplexMethodBAndCNegative() {
        UserService userService = new UserService();
        assertEquals("B et C sont négatifs", userService.complexMethod(1, -1, -1));
    }

    @Test
    public void testComplexMethodANegative() {
        UserService userService = new UserService();
        assertEquals("A est négatif", userService.complexMethod(-1, 1, 1));
    }
}
