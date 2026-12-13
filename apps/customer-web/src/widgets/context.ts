import type { Booking, Customer, Experience, Points, Search } from "../api";
import type { Tokens } from "../theme/themes";

/** Everything a home-screen widget may read. Widgets never fetch on their own. */
export interface WidgetProps {
  experience: Experience;
  customer: Customer;
  tokens: Tokens;
  search: Search;
  onSearchChange: (search: Search) => void;
  onSubmit: () => void;
  /** Live balance from the bank's loyalty system; null while loading or if it is down. */
  points: Points | null;
  /** The customer's bookings, newest first; null while loading or if unavailable. */
  trips: Booking[] | null;
}
