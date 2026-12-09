type PageHeaderProps = {
  title: string;
  lead: string;
};

export function PageHeader({ title, lead }: PageHeaderProps) {
  return (
    <>
      <h1>{title}</h1>
      <p className="lead">{lead}</p>
    </>
  );
}
