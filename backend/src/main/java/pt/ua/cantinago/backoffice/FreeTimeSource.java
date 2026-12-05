package pt.ua.cantinago.backoffice;

import java.util.List;

/** US5.3: every courier's weekly free time (SCRUM-45), provided by the orders module. */
public interface FreeTimeSource {

    List<CourierSlot> slots();
}
