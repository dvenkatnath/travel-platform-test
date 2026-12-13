import type { Customer, Experience, Search } from "../api";
import { tokensForExperience } from "../theme/themes";
import { widgetFor } from "../widgets/registry";
import { Header } from "./Header";

interface Props {
  experience: Experience;
  customer: Customer;
  search: Search;
  onSearchChange: (s: Search) => void;
  onSubmit: () => void;
}

/** Home is composed from the bank's layout: widgets render in the order the bank chose. */
export function Home({ experience, customer, search, onSearchChange, onSubmit }: Props) {
  const tokens = tokensForExperience(experience);
  const props = { experience, customer, tokens, search, onSearchChange, onSubmit };
  return (
    <>
      <Header experience={experience} />
      <main className="home" data-layout-version={experience.layout.version}>
        {experience.layout.widgets.map((name, i) => {
          const Widget = widgetFor(name);
          return Widget ? <Widget key={`${name}-${i}`} {...props} /> : null;
        })}
      </main>
    </>
  );
}
