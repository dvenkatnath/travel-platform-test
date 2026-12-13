import type { Customer, Experience, Search } from "../api";
import type { Tokens } from "../theme/themes";

/** Everything a home-screen widget may read. Widgets never fetch on their own. */
export interface WidgetProps {
  experience: Experience;
  customer: Customer;
  tokens: Tokens;
  search: Search;
  onSearchChange: (search: Search) => void;
  onSubmit: () => void;
}
