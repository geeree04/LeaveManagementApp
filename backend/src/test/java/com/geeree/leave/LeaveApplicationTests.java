package com.geeree.leave;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** The whole application starts, migrations apply, and entities match the schema. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class LeaveApplicationTests {

    @Test
    void contextLoads() {
    }
}
