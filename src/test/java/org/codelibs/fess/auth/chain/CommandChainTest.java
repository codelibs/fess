/*
 * Copyright 2012-2025 CodeLibs Project and the Others.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language
 * governing permissions and limitations under the License.
 */
package org.codelibs.fess.auth.chain;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.codelibs.fess.exception.CommandExecutionException;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

public class CommandChainTest extends UnitFessTestCase {

    private static final String[] UPDATE = { "update-command" };

    private static final String[] DELETE = { "delete-command" };

    private final List<String> executed = new ArrayList<>();

    private CommandChain createChain(final int exitCode) {
        final CommandChain chain = new CommandChain() {
            @Override
            protected int executeCommand(final String[] commands, final String username, final String password) {
                executed.add(commands[0] + ":" + username);
                return exitCode;
            }
        };
        chain.setUpdateCommand(UPDATE);
        chain.setDeleteCommand(DELETE);
        return chain;
    }

    private static User createUser(final String name, final String password) {
        final User user = new User();
        user.setName(name);
        user.setOriginalPassword(password);
        return user;
    }

    @Test
    public void test_successfulCommand() {
        final CommandChain chain = createChain(0);

        chain.update(createUser("taro", "pass"));
        assertTrue(chain.changePassword("taro", "pass"));
        chain.delete(createUser("taro", null));

        assertEquals("[update-command:taro, update-command:taro, delete-command:taro]", executed.toString());
    }

    @Test
    public void test_update_failedCommand() {
        final CommandChain chain = createChain(1);

        final CommandExecutionException e = assertThrows(CommandExecutionException.class, () -> chain.update(createUser("taro", "pass")));

        assertEquals("The command exited with code 1.", e.getMessage());
    }

    @Test
    public void test_changePassword_failedCommand() {
        final CommandChain chain = createChain(2);

        final CommandExecutionException e = assertThrows(CommandExecutionException.class, () -> chain.changePassword("taro", "pass"));

        assertEquals("The command exited with code 2.", e.getMessage());
    }

    @Test
    public void test_delete_failedCommand() {
        final CommandChain chain = createChain(3);

        final CommandExecutionException e = assertThrows(CommandExecutionException.class, () -> chain.delete(createUser("taro", null)));

        assertEquals("The command exited with code 3.", e.getMessage());
    }

    @Test
    public void test_noCommandForOtherUsersOrBlankPassword() {
        final CommandChain chain = createChain(1);
        chain.update(createUser("taro", null));
        assertTrue(chain.changePassword("taro", ""));

        chain.setTargetUsers(new String[] { "admin" });
        chain.update(createUser("taro", "pass"));
        assertTrue(chain.changePassword("taro", "pass"));
        chain.delete(createUser("taro", null));

        assertEquals("[]", executed.toString());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void test_exitCodeOfProcess() {
        final CommandChain chain = new CommandChain();
        chain.setUpdateCommand(new String[] { "/bin/sh", "-c", "exit 4" });

        final CommandExecutionException e = assertThrows(CommandExecutionException.class, () -> chain.changePassword("taro", "pass"));

        assertEquals("The command exited with code 4.", e.getMessage());
    }
}
