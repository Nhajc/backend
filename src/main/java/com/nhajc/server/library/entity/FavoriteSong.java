package com.nhajc.server.library.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "user_favorite_songs")
@AttributeOverride(name = "id.itemId", column = @Column(name = "song_id"))
public class FavoriteSong extends LibraryEntry {
    protected FavoriteSong() {}

    public FavoriteSong(LibraryId id) {
        super(id);
    }
}
