package dev.leaklab;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;


class LeakLabServiceTest {

    @Test
    void evictsLeastRecentlyUsedEntry() {
        
        //arrange
        LeakLabService leakLabService = new LeakLabService(2);

        //act : isi cache dengan 2 entri userId
        leakLabService.saveSession("user1");

        leakLabService.saveSession("user2");

        // Access user1 -> user1 menjadi most recently used
        leakLabService.getSession("user1");

        //masukan entri baru untuk memicu penghapusan entri paling lama (user2)
        leakLabService.saveSession("user3");

        //assert
        assertThat(leakLabService.containsKey("user1")).isTrue();
        assertThat(leakLabService.containsKey("user2")).isFalse();
        assertThat(leakLabService.containsKey("user3")).isTrue();
    
    }
    
}
