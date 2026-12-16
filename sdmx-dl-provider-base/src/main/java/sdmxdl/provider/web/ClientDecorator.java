package sdmxdl.provider.web;

import lombok.NonNull;
import nbbrd.design.NotThreadSafe;

@NotThreadSafe
public interface ClientDecorator extends Client {

    @NonNull Client getDecorated();
}
