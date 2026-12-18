import { Button } from "@mantine/core";
import { IconFileReport } from "@tabler/icons-react";

export function ReportButton() {
  return (
    <Button
      component="a"
      href="/api/boxes/html"
      target="_blank"
      leftSection={<IconFileReport size={18} />}
      color="teal"
      size="sm"
    >
      Топ-5 марок
    </Button>
  );
}
