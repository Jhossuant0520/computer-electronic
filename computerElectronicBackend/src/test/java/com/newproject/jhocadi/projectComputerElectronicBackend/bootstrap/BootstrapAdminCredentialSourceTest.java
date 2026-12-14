package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BootstrapAdminCredentialSourceTest {

    @Test
    @DisplayName("Ownership exige exactamente yes (explícito)")
    void ownershipConfirmation() {
        assertThat(BootstrapAdminCredentialSource.isOwnedConfirmed("yes")).isTrue();
        assertThat(BootstrapAdminCredentialSource.isOwnedConfirmed("YES")).isTrue();
        assertThat(BootstrapAdminCredentialSource.isOwnedConfirmed("y")).isFalse();
        assertThat(BootstrapAdminCredentialSource.isOwnedConfirmed("true")).isFalse();
        assertThat(BootstrapAdminCredentialSource.isOwnedConfirmed("si")).isFalse();
        assertThat(BootstrapAdminCredentialSource.isOwnedConfirmed(null)).isFalse();
        assertThat(BootstrapAdminCredentialSource.isOwnedConfirmed("")).isFalse();
    }

    @Test
    @DisplayName("Política de contraseña del bootstrap")
    void politicaPasswordBootstrap() {
        assertThat(BootstrapAdminService.validateBootstrapPassword("SecretPass1!".toCharArray())).isNull();
        assertThat(BootstrapAdminService.validateBootstrapPassword("short".toCharArray())).isNotNull();
        assertThat(BootstrapAdminService.validateBootstrapPassword("secretpass1!".toCharArray()))
            .containsIgnoringCase("mayúscula");
        assertThat(BootstrapAdminService.validateBootstrapPassword("SECRETPASS1!".toCharArray()))
            .containsIgnoringCase("minúscula");
        assertThat(BootstrapAdminService.validateBootstrapPassword("SecretPass!".toCharArray()))
            .containsIgnoringCase("número");
        assertThat(BootstrapAdminService.validateBootstrapPassword("SecretPass1".toCharArray()))
            .containsIgnoringCase("especial");
    }

    @Test
    @DisplayName("clearPassword limpia el buffer en memoria")
    void clearPassword() {
        char[] pass = "SecretPass1!".toCharArray();
        BootstrapAdminCredentials creds =
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", pass, true);
        creds.clearPassword();
        assertThat(new String(pass)).isEqualTo("\0".repeat("SecretPass1!".length()));
    }
}
