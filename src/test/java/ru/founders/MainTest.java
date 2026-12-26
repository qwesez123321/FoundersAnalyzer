package ru.founders;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class MainTest {

    @Test
    void shouldDemonstrateAllOwnershipScenarios() {

        ByteArrayOutputStream buffer =
                new ByteArrayOutputStream();

        try (PrintStream output = new PrintStream(
                buffer,
                true,
                StandardCharsets.UTF_8
        )) {
            Main.run(output);
        }

        String result =
                buffer.toString(StandardCharsets.UTF_8)
                        .replace("\r\n", "\n");

        assertAll(

                () -> assertTrue(result.contains(
                        "Дата расчёта: 2025-06-01"
                )),

                () -> assertTrue(result.contains("""
                        Компания: Компания А
                        Статус: COMPLETE
                        Иванов Иван Иванович: известная доля 75%
                        Петров Петр Петрович: известная доля 25%
                        Сумма известных долей: 100%
                        Нераспределённая доля: 0%
                        """)),

                () -> assertTrue(result.contains("""
                        Компания: Компания с неизвестной долей
                        Статус: INCOMPLETE
                        Иванов Иван Иванович: известная доля 60%
                        Петров Петр Петрович: известная доля 0% (есть неизвестная составляющая)
                        Сумма известных долей: 60%
                        Нераспределённая доля: 40%
                        """)),

                () -> assertTrue(result.contains("""
                        Компания: Компания с некорректными долями
                        Статус: INVALID
                        Некорректные доли у компаний с ID:
                        """.stripTrailing())),

                () -> assertTrue(result.contains("""
                        Компания: Компания с замкнутым циклом
                        Статус: UNALLOCATED
                        Сумма известных долей: 0%
                        Нераспределённая доля: 100%
                        """))
        );
    }
}