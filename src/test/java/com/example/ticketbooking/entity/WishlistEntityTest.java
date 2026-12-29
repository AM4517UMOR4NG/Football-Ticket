package com.example.ticketbooking.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WishlistEntityTest {

    @Test
    void defaultsAndNotificationFlagsWork() {
        Wishlist wishlist = new Wishlist();
        assertNotNull(wishlist.getAddedDate());
        assertEquals(Boolean.FALSE, wishlist.getNotifyOnPriceDrop());
        assertEquals(Boolean.TRUE, wishlist.getNotifyBeforeEvent());

        wishlist.setId(3L);
        wishlist.setNotifyOnPriceDrop(true);
        wishlist.setNotifyBeforeEvent(false);

        assertEquals(3L, wishlist.getId());
        assertEquals(Boolean.TRUE, wishlist.getNotifyOnPriceDrop());
        assertEquals(Boolean.FALSE, wishlist.getNotifyBeforeEvent());
        assertFalse(wishlist.toString().contains("user="));
    }
}
