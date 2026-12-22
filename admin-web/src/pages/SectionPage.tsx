import PageHeading from "../components/ui/PageHeading";
import { EmptyState } from "../components/ui/StatePanels";

type SectionPageProps = {
  title: string;
  description: string;
};

export default function SectionPage({ title, description }: SectionPageProps) {
  return (
    <>
      <PageHeading description={description} title={title} />
      <section className="rounded-xl border border-border bg-white">
        <EmptyState
          description="This section is a navigation and design preview only. Its data and actions will be implemented in a later phase."
          title={`${title} isn’t available yet`}
        />
      </section>
    </>
  );
}
