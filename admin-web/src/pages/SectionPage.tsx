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
          description="This section is planned for a later UniFix phase. No incomplete actions or sample data are shown here."
          title={`${title} — coming soon`}
        />
      </section>
    </>
  );
}
