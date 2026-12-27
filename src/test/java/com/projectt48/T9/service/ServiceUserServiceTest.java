package com.projectt48.T9.service;

import com.projectt48.T9.db.AccountDataBase;
import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.db.ServiceUserDataBase;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Qui suspend et qui réactive un compte. */
class ServiceUserServiceTest {

    private static final String USER = "alice";

    @BeforeEach
    void anActiveAccount() {
        assertTrue(DbParam.jdbcUrl().replace('\\', '/').contains("/target/program-data/"),
                "ce test efface des données : il ne tourne que sur la base de test, pas sur " + DbParam.jdbcUrl());
        new AccountDataBase().deleteAccount(USER);
        ServiceUserService.insertOrUpdateUserToConnect(USER);
    }

    @Test
    void theSwitchSuspendsThenActivates() {
        assertEquals(UserServiceStatus.userEnabled, ServiceUserService.getUserStatus(USER));
        ServiceUserService.insertOrUpdateUserInService(USER);
        assertEquals(UserServiceStatus.userDisabledManual, ServiceUserService.getUserStatus(USER));
        ServiceUserService.insertOrUpdateUserInService(USER);
        assertEquals(UserServiceStatus.userEnabled, ServiceUserService.getUserStatus(USER));
    }

    @Test
    void aSignInDoesNotLiftASuspension() {
        ServiceUserService.addManualDisable(USER);

        ServiceUserService.insertOrUpdateUserToConnect(USER);

        assertEquals(UserServiceStatus.userDisabledManual, ServiceUserService.getUserStatus(USER));
    }

    @Test
    void theSwitchLeavesAnExpiredAccountAndASignInBringsItBack() {
        new ServiceUserDataBase().saveOrUpdateUser(USER, 1, UserServiceStatus.userDisabledDelay);

        ServiceUserService.insertOrUpdateUserInService(USER);
        assertEquals(UserServiceStatus.userDisabledDelay, ServiceUserService.getUserStatus(USER));

        ServiceUserService.insertOrUpdateUserToConnect(USER);
        assertEquals(UserServiceStatus.userEnabled, ServiceUserService.getUserStatus(USER));
    }
}
