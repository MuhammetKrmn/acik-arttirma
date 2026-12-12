package com.acikarttirma.repository;

import com.acikarttirma.model.Room;
import com.acikarttirma.model.enums.RoomStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomRepository extends JpaRepository<Room, Long> {

    /** Herkese açık (özel olmayan) odalar: açık oda listesi. */
    List<Room> findByStatusAndPrivateRoomFalse(RoomStatus status);

    /** Hızlı eşleşme: herkese açık odalar, en eskisi önce (süre sınırı yok, terk edilen odaları lobi temizler). */
    List<Room> findByStatusAndPrivateRoomFalseOrderByIdAsc(RoomStatus status);

    /** Yeni oda kodunun başka bir odada kullanılıp kullanılmadığı. */
    boolean existsByRoomCode(String roomCode);

    /** Odaya Katıl: kodu verilen oda. Kod büyük harfle saklanır. */
    Optional<Room> findByRoomCode(String roomCode);

    /** Katılma ve çıkma sırasında odayı kilitler: iki kişi aynı anda 3. oyuncu olamaz. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r where r.id = :id")
    Optional<Room> findByIdForUpdate(@Param("id") Long id);
}