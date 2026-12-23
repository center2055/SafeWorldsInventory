package dev.center2055.safeworldsinventory.state;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Damaged files must be reported, never quietly read as "no items". */
class PlayerStateParseTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "meta:\n  name: Bob\n",
            "present: [INVENTORY]\n",
            "meta: {name: Bob}\npresent: [INVENTORY]\ninventory: {size: 36, items: {'3': 'not an item'}}\n",
            "meta: {name: Bob}\npresent: [INVENTORY]\ninventory: {size: 36, items: {'36': x}}\n",
            "meta: {name: Bob}\npresent: [INVENTORY]\ninventory: {size: 9999}\n",
            "meta: {name: Bob}\npresent: [OFFHAND]\noffhand: 5\n",
            "meta: {name: Bob}\npresent: [POTION_EFFECTS]\npotion-effects: [speed]\n",
            "meta: {name: Bob\npresent"
    })
    void damagedFilesAreRejected(String text) {
        assertThrows(StateStorageException.class, () -> PlayerStateStorage.parse(text));
    }

    @Test
    void anEmptyInventoryIsFine() throws StateStorageException {
        PlayerState state = PlayerStateStorage.parse("""
                meta: {name: Bob, group: creative}
                present: [INVENTORY, ARMOR, XP, SOMETHING_FROM_THE_FUTURE]
                inventory: {size: 36, items: {}}
                """);
        assertTrue(state.isItemsEmpty());
        assertTrue(state.present().equals(EnumSet.of(Category.INVENTORY, Category.ARMOR, Category.XP)));
    }
}
