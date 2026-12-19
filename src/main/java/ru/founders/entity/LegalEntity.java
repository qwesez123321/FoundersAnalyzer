package ru.founders.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "legal_entities")
public class LegalEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    protected LegalEntity() {
    }

    public LegalEntity(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "Название юридического лица не может быть пустым"
            );
        }

        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}