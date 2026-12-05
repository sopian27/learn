package dev.clinic.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;
import dev.clinic.domain.Users;

@Repository
public interface UsersRepository extends JpaRepository<Users, Integer> {

    @Query("SELECT o FROM Users o")
    List<Users> list();

    

}