package com.nhajc.server.library.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "user_followed_artists")
@AttributeOverride(name = "id.itemId", column = @Column(name = "artist_id"))
public class FollowedArtist extends LibraryEntry {
    protected FollowedArtist() {}

    public FollowedArtist(LibraryId id) {
        super(id);
    }
}
